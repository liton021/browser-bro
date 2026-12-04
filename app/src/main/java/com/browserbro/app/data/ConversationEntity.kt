package com.browserbro.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One saved AI conversation. Messages are stored as JSON so the whole thread
 * (including reasoning blocks) can be restored exactly as the user left it.
 */
@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val messagesJson: String,
    val createdAt: Long,
    val updatedAt: Long
)
