// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.clock.ring

import android.util.Log
import com.goreecloud.clock.schedule.State
import com.goreecloud.clock.schedule.StateText
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/**
 * The saved state, in storage that is open before the first unlock. It keeps the version before, so a damaged file
 * costs at most the last change.
 */
class Store(private val folder: File) {
    private val now get() = File(folder, "state")
    private val before get() = File(folder, "state.before")

    fun read(): State {
        for (file in listOf(now, before)) {
            val state = try {
                if (file.isFile) StateText.read(file.readText()) else continue
            } catch (e: IOException) {
                Log.e(TAG, "Could not read ${file.name}", e)
                null
            }
            if (state != null) return state
            Log.e(TAG, "${file.name} is damaged")
        }
        return State()
    }

    /** Throws when it could not be saved. Nothing may be called set before this returned. */
    fun write(state: State) {
        folder.mkdirs()
        val new = File(folder, "state.new")
        FileOutputStream(new).use {
            it.write(StateText.write(state).toByteArray())
            it.fd.sync()
        }
        // Only a good file becomes the copy from before.
        if (now.isFile && StateText.read(now.readText()) != null) Files.move(now.toPath(), before.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        Files.move(new.toPath(), now.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    }
}

internal const val TAG = "GoreeCloudClock"
