package com.securevault.app.domain.model

data class Folder(
    val id: Long = 0,
    val name: String,
    val createdAt: Long,
    val itemCount: Int = 0
)
