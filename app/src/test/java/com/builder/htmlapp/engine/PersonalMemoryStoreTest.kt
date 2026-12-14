package com.fathyoman.appfactory

import com.builder.htmlapp.engine.*
import com.builder.htmlapp.engine.PersonalMemory.Kind
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class PersonalMemoryStoreTest {
    private val key = ByteArray(32) { (it * 3).toByte() }
    private fun tmp(): File = File.createTempFile("nova-mem", ".bin").also { it.delete() }

    @Test fun survivesRestart() {
        val f = tmp(); val a = PersonalMemory()
        a.add(Kind.PREFERENCE, "ردود قصيرة"); a.add(Kind.TASK, "رتبت الملاحظات")
        assertTrue(PersonalMemoryStore.save(a, f, key))
        val b = PersonalMemory()
        assertTrue(PersonalMemoryStore.load(b, f, key))
        assertEquals(listOf("ردود قصيرة", "رتبت الملاحظات"), b.list().map { it.text })
        b.add(Kind.TASK, "جديد"); assertTrue(b.list().last().id > a.list().last().id)
        f.delete()
    }

    @Test fun fileIsEncrypted() {
        val f = tmp(); val a = PersonalMemory(); a.add(Kind.PREFERENCE, "visible-marker-text")
        PersonalMemoryStore.save(a, f, key)
        assertFalse(String(f.readBytes(), Charsets.ISO_8859_1).contains("visible-marker-text")); f.delete()
    }

    @Test fun wrongKeyOrDamagedFileLeavesMemoryUntouched() {
        val f = tmp(); val a = PersonalMemory(); a.add(Kind.TASK, "x1")
        PersonalMemoryStore.save(a, f, key)
        val b = PersonalMemory(); b.add(Kind.TASK, "keep me")
        assertFalse(PersonalMemoryStore.load(b, f, ByteArray(32)))
        assertEquals(listOf("keep me"), b.list().map { it.text })
        f.writeBytes(f.readBytes().copyOf(20))
        assertFalse(PersonalMemoryStore.load(b, f, key)); f.delete()
    }

    @Test fun missingFileIsEmptyMemory() {
        assertTrue(PersonalMemoryStore.load(PersonalMemory(), tmp(), key))
        assertFalse(PersonalMemoryStore.importFrom(PersonalMemory(), tmp(), key))
    }

    @Test fun exportAndImportBackup() {
        val f = tmp(); val a = PersonalMemory(); a.add(Kind.PREFERENCE, "شاي")
        assertTrue(PersonalMemoryStore.exportTo(a, f, key))
        val b = PersonalMemory(); assertTrue(PersonalMemoryStore.importFrom(b, f, key))
        assertEquals(1, b.list().size); f.delete()
    }

    @Test fun deleteIsPersistedToo() {
        val f = tmp(); val a = PersonalMemory(); val id = (a.add(Kind.TASK, "to delete") as PersonalMemory.Add.Ok).id
        PersonalMemoryStore.save(a, f, key); a.delete(id); PersonalMemoryStore.save(a, f, key)
        val b = PersonalMemory(); PersonalMemoryStore.load(b, f, key); assertEquals(0, b.list().size); f.delete()
    }
}
