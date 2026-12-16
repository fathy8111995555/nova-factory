package com.nova.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.nova.ui.ChatMessage
import com.nova.ui.ChatStore

/** One local transcript. It never touches the network or the old app's data. */
internal open class AndroidChatStore(context: Context, name: String = "nova-chat.db") :
    SQLiteOpenHelper(context.applicationContext, name, null, 1), ChatStore {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE messages (_id INTEGER PRIMARY KEY, from_user INTEGER NOT NULL, text TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("No migration for this database version")
    }

    override fun read(): List<ChatMessage> = readableDatabase.query(
        "messages", arrayOf("_id", "from_user", "text"), null, null, null, null, "_id ASC"
    ).use { cursor -> buildList {
        while (cursor.moveToNext()) add(ChatMessage(cursor.getLong(0), cursor.getInt(1) != 0, cursor.getString(2)))
    } }

    override fun append(fromUser: Boolean, text: String): ChatMessage {
        val values = ContentValues().apply { put("from_user", fromUser); put("text", text) }
        val id = writableDatabase.insertOrThrow("messages", null, values)
        return ChatMessage(id, fromUser, text)
    }
}
