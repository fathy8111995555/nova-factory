package com.nova.app

import android.content.Context
import com.nova.agent.asr.AsrFiles
import com.nova.agent.asr.AsrRecognizer
import com.nova.ui.asr.NawahAsr
import java.io.File

/**
 * Where the speech model lives on the phone, and whether it is there.
 *
 * The same directory the old app used (`files/asr`), holding the files [AsrFiles] pins. Nothing is
 * bundled in the APK: 72 MB in every install is paid by everyone, and the pins are what make a
 * downloaded copy verifiable. The app does not download it yet, so a phone without the files says
 * exactly that in the microphone line instead of pretending it heard nothing.
 */
object AsrOnDevice {

    fun dir(context: Context): File = File(context.filesDir, "asr").apply { mkdirs() }

    fun ready(context: Context): Boolean = NawahAsr(dir(context)).isReady()

    fun recognizer(context: Context): AsrRecognizer = NawahAsr(dir(context))

    /** The five names a complete install has, for the diagnostics screen and the device harness. */
    fun expected(): List<String> = AsrFiles.files.map { it.name }

    fun missing(context: Context): List<String> =
        expected().filterNot { File(dir(context), it).isFile }
}
