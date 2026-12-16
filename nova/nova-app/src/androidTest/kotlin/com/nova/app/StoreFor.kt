package com.nova.app

import android.content.Context

/** The shipped store, pointed at a named database so a test never touches the real transcript. */
internal class StoreFor(context: Context, name: String) : AndroidChatStore(context, name)
