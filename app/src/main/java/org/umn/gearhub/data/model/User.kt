package org.umn.gearhub.data.model

data class User(
    val name: String,
    val email: String,
    val balance: Int = 250_000,
    val isVerified: Boolean = false
)