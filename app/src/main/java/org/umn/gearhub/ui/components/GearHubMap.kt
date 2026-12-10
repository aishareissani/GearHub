package org.umn.gearhub.ui.components

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.infowindow.InfoWindow
import org.osmdroid.views.overlay.Polygon
import org.umn.gearhub.data.model.GPSLocation
import java.io.File

private const val MAP_ZOOM = 15.0
private const val ACCURACY_FILL_ALPHA = 0x33
private const val ACCURACY_STROKE_WIDTH = 2f

/**
 * OpenStreetMap view centered on [center] with a single marker labeled [markerTitle].
 * A translucent circle of [accuracyMeters] radius is drawn when it is greater than zero.
 * Renders an empty surface while [center] is null.
 */
@Composable
fun GearHubMap(
    center: GPSLocation?,
    markerTitle: String,
    accuracyMeters: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (center != null) {
            OsmMapView(
                center = center,
                markerTitle = markerTitle,
                accuracyMeters = accuracyMeters,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun OsmMapView(
    center: GPSLocation,
    markerTitle: String,
    accuracyMeters: Float,
    modifier: Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val accentColor = MaterialTheme.colorScheme.primary.toArgb()
    val mapView = remember(context) { createMapView(context) }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    LaunchedEffect(mapView, center, markerTitle, accuracyMeters, accentColor) {
        showLocation(mapView, center, markerTitle, accuracyMeters, accentColor)
    }

    AndroidView(factory = { mapView }, modifier = modifier)
}

private fun createMapView(context: Context): MapView {
    Configuration.getInstance().apply {
        userAgentValue = context.packageName
        osmdroidBasePath = File(context.cacheDir, "osmdroid")
        osmdroidTileCache = File(osmdroidBasePath, "tiles")
    }
    return MapView(context).apply {
        setTileSource(TileSourceFactory.MAPNIK)
        setMultiTouchControls(true)
        isTilesScaledToDpi = true
        controller.setZoom(MAP_ZOOM)
    }
}

private fun showLocation(
    mapView: MapView,
    center: GPSLocation,
    markerTitle: String,
    accuracyMeters: Float,
    accentColor: Int
) {
    val point = GeoPoint(center.latitude, center.longitude)
    InfoWindow.closeAllInfoWindowsOn(mapView)
    mapView.overlays.clear()
    if (accuracyMeters > 0f) {
        mapView.overlays.add(accuracyCircle(point, accuracyMeters.toDouble(), accentColor))
    }
    val marker = Marker(mapView).apply {
        position = point
        title = markerTitle
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
    }
    mapView.overlays.add(marker)
    mapView.overlays.add(CopyrightOverlay(mapView.context))
    mapView.controller.setZoom(MAP_ZOOM)
    mapView.controller.setCenter(point)
    marker.showInfoWindow()
    mapView.invalidate()
}

private fun accuracyCircle(center: GeoPoint, radiusMeters: Double, color: Int): Polygon =
    Polygon().apply {
        points = Polygon.pointsAsCircle(center, radiusMeters)
        fillPaint.color = ColorUtils.setAlphaComponent(color, ACCURACY_FILL_ALPHA)
        outlinePaint.color = color
        outlinePaint.strokeWidth = ACCURACY_STROKE_WIDTH
    }
