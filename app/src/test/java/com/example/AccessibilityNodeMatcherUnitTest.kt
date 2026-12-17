package com.example

import com.example.service.AccessibilityNodeMatcher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityNodeMatcherUnitTest {

    @Test
    fun isClearCacheButton_matchesSupportedLanguages() {
        val validLabels = listOf(
            "Borrar caché",
            "Eliminar caché",
            "Limpiar caché",
            "Vaciar caché",
            "Clear cache",
            "Delete cache",
            "Limpar cache",
            "Vider le cache",
            "Effacer le cache",
            "Cache leeren",
            "Cache löschen",
            "Svuota cache",
            "Cancella cache",
            "Cache wissen",
            "Önbelleği temizle",
            "Wyczyść pamięć podręczną",
            "Очистить кэш",
            "Очистить кеш",
        )

        for (label in validLabels) {
            assertTrue("Expected '$label' to match", AccessibilityNodeMatcher.isClearCacheButton(label, null, null))
        }
    }

    @Test
    fun isClearCacheButton_neverMatchesDataStorageOrGenericButton2() {
        val forbiddenOrNonButtons = listOf(
            Triple("Borrar datos", null, null),
            Triple("Eliminar datos", null, "com.android.settings:id/button1"),
            Triple("Clear data", null, "com.android.settings:id/button2"),
            Triple("Clear storage", null, "com.android.settings:id/button2"),
            Triple("Liberar espacio de almacenamiento", null, null),
            Triple("Limpar dados", null, null),
            Triple("Effacer les données", null, null),
            Triple("Daten löschen", null, null),
            Triple("Cancella dati", null, null),
            Triple("Administrar espacio", null, null),
            Triple("Manage space", null, null),
            Triple("Almacenamiento y caché", null, null),
            Triple("Storage & cache", null, null),
            Triple("Caché: 45 MB", null, null),
            Triple("128 MB", null, "com.android.settings:id/button2"),
            Triple("Clear data", null, "com.android.settings:id/clear_cache_button"),
        )

        for ((text, desc, viewId) in forbiddenOrNonButtons) {
            assertFalse(
                "Expected '$text' ($viewId) NOT to match",
                AccessibilityNodeMatcher.isClearCacheButton(text, desc, viewId),
            )
        }
    }

    @Test
    fun isStorageRow_matchesSupportedLanguagesAndIgnoresRamRow() {
        val storageRows = listOf(
            "Almacenamiento",
            "Almacenamiento y caché",
            "Uso de almacenamiento",
            "Espacio de almacenamiento",
            "Storage",
            "Storage & cache",
            "Storage usage",
            "App storage",
            "Armazenamento e cache",
            "Stockage et cache",
            "Speicher und Cache",
            "Spazio di archiviazione e cache",
            "Opslag en cache",
            "Depolama ve önbellek",
            "Хранилище и кэш",
        )

        for (label in storageRows) {
            assertTrue("Expected '$label' to match storage row", AccessibilityNodeMatcher.isStorageRow(label, null))
        }

        // Samsung One UI has a separate "Memoria" / "Memory" row for RAM that should not be clicked
        assertFalse(AccessibilityNodeMatcher.isStorageRow("Memoria", null))
        assertFalse(AccessibilityNodeMatcher.isStorageRow("Memory", null))
    }

    @Test
    fun isCacheConfirmationDialog_acceptsCachePromptAndRejectsDataPrompt() {
        assertTrue(
            AccessibilityNodeMatcher.isCacheConfirmationDialog(
                listOf("¿Limpiar caché?", "Cancelar", "Aceptar"),
            ),
        )
        assertTrue(
            AccessibilityNodeMatcher.isCacheConfirmationDialog(
                listOf("Clear cache?", "Cancel", "OK"),
            ),
        )
        assertFalse(
            AccessibilityNodeMatcher.isCacheConfirmationDialog(
                listOf("¿Borrar todos los datos?", "Se eliminarán archivos y cuentas", "Aceptar"),
            ),
        )
        assertFalse(
            AccessibilityNodeMatcher.isCacheConfirmationDialog(
                listOf("Clear app data?", "All files will be deleted", "OK"),
            ),
        )

        assertTrue(AccessibilityNodeMatcher.isPositiveDialogConfirmButton("Aceptar", null, "android:id/button1"))
        assertTrue(AccessibilityNodeMatcher.isPositiveDialogConfirmButton("OK", null, null))
        assertFalse(AccessibilityNodeMatcher.isPositiveDialogConfirmButton("Borrar datos", null, "android:id/button1"))
    }

    @Test
    fun isForceStopButton_matchesSupportedLanguagesAndNeverMatchesUninstallOrData() {
        val validLabels = listOf(
            "Forzar detención",
            "Forzar la detención",
            "Force stop",
            "Forçar parada",
            "Forcer l'arrêt",
            "Beenden erzwingen",
            "Interruzione forzata",
            "Gedwongen stoppen",
            "Durmaya zorla",
            "Wymuś zatrzymanie",
            "Остановить",
        )
        for (label in validLabels) {
            assertTrue("Expected '$label' to match force stop", AccessibilityNodeMatcher.isForceStopButton(label, null, null))
        }

        val forbiddenLabels = listOf(
            "Desinstalar",
            "Uninstall",
            "Desactivar",
            "Inhabilitar",
            "Disable",
            "Abrir",
            "Open",
            "Borrar datos",
            "Clear data",
        )
        for (label in forbiddenLabels) {
            assertFalse("Expected '$label' NOT to match force stop", AccessibilityNodeMatcher.isForceStopButton(label, null, null))
        }
    }

    @Test
    fun isForceStopConfirmationDialog_acceptsForceStopAndRejectsUninstall() {
        assertTrue(
            AccessibilityNodeMatcher.isForceStopConfirmationDialog(
                listOf("¿Forzar la detención?", "Si fuerzas la detención, es posible que no funcione correctamente.", "Aceptar"),
            ),
        )
        assertTrue(
            AccessibilityNodeMatcher.isForceStopConfirmationDialog(
                listOf("Force stop?", "If you force stop an app, it may misbehave.", "OK"),
            ),
        )
        assertFalse(
            AccessibilityNodeMatcher.isForceStopConfirmationDialog(
                listOf("¿Desinstalar esta app?", "Se borrarán todos los datos", "Aceptar"),
            ),
        )
        assertTrue(AccessibilityNodeMatcher.isPositiveForceStopConfirmButton("Aceptar", null, "android:id/button1"))
        assertTrue(AccessibilityNodeMatcher.isPositiveForceStopConfirmButton("Forzar detención", null, null))
        assertFalse(AccessibilityNodeMatcher.isPositiveForceStopConfirmButton("Desinstalar", null, "android:id/button1"))
    }

    @Test
    fun recentsProtectionAndDismissal_behavesSafely() {
        assertTrue(AccessibilityNodeMatcher.isBlueCleanLabel(listOf("BlueClean", "Cerrar")))
        assertFalse(AccessibilityNodeMatcher.isBlueCleanLabel(listOf("YouTube", "Brawl Stars")))

        assertTrue(AccessibilityNodeMatcher.isRecentsSystemControlText("Cerrar todo"))
        assertTrue(AccessibilityNodeMatcher.isRecentsSystemControlText("Clear all"))
        assertTrue(AccessibilityNodeMatcher.isRecentsSystemControlText("Captura de pantalla"))
        assertFalse(AccessibilityNodeMatcher.isRecentsSystemControlText("YouTube"))

        assertTrue(AccessibilityNodeMatcher.isRecentsEmptyMessage(listOf("No hay elementos recientes")))
        assertTrue(AccessibilityNodeMatcher.isRecentsEmptyMessage(listOf("No recent items")))
        assertFalse(AccessibilityNodeMatcher.isRecentsEmptyMessage(listOf("BlueClean")))

        assertTrue(AccessibilityNodeMatcher.isTaskDismissButton("Cerrar", null, null))
        assertTrue(AccessibilityNodeMatcher.isTaskDismissButton(null, "Dismiss", "com.android.launcher3:id/dismiss_task"))
        assertFalse(AccessibilityNodeMatcher.isTaskDismissButton("Cerrar todo", null, null))
    }
}
