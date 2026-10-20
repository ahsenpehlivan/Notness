package com.notsen.agust.data.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class Folder(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val colorHex: Long = 0xFF2563EB, // Default Royal Blue
    val icon: String = "folder",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
