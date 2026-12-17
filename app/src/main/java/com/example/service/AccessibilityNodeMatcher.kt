package com.example.service

import java.text.Normalizer

internal object AccessibilityNodeMatcher {

    fun normalizeText(input: String?): String {
        if (input.isNullOrBlank()) return ""
        val decomposed = Normalizer.normalize(input.lowercase().trim(), Normalizer.Form.NFD)
        return decomposed
            .replace(DIACRITICS_REGEX, "")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    fun isClearCacheButton(
        text: String?,
        contentDescription: String?,
        viewIdResourceName: String?,
    ): Boolean {
        val normText = normalizeText(text)
        val normDesc = normalizeText(contentDescription)
        val combined = listOf(normText, normDesc).filter { it.isNotEmpty() }.joinToString(" ")
        val viewId = viewIdResourceName?.lowercase().orEmpty()

        // Never match any node mentioning user data, files, storage, or management actions
        if (containsForbiddenKeyword(combined)) {
            return false
        }

        val matchesExplicitLabel = CLEAR_CACHE_LABELS.any { label ->
            normText == label ||
                normDesc == label ||
                combined.contains(label)
        }
        if (matchesExplicitLabel) {
            return true
        }

        // Also match "<verb> ... <cache>" phrases in supported languages when free of data/storage terms
        if (containsCacheKeyword(combined) && containsClearVerb(combined)) {
            return true
        }

        // Only allow explicit clear_cache resource IDs (never generic button2) and verify no data wording
        val matchesExplicitViewId = viewId.endsWith("clear_cache") ||
            viewId.endsWith("clear_cache_button")
        return matchesExplicitViewId && (combined.isEmpty() || containsCacheKeyword(combined))
    }

    fun isStorageRow(
        text: String?,
        contentDescription: String?,
    ): Boolean {
        val normText = normalizeText(text)
        val normDesc = normalizeText(contentDescription)
        val matchesText = normText.isNotEmpty() && STORAGE_ROW_LABELS.any { label ->
            normText == label || normText.startsWith("$label ")
        }
        val matchesDesc = normDesc.isNotEmpty() && STORAGE_ROW_LABELS.any { label ->
            normDesc == label || normDesc.startsWith("$label ")
        }
        return matchesText || matchesDesc
    }

    fun isCacheConfirmationDialog(windowTexts: List<String>): Boolean {
        if (windowTexts.isEmpty()) return false
        val normalizedTexts = windowTexts.map { normalizeText(it) }.filter { it.isNotEmpty() }
        if (normalizedTexts.isEmpty()) return false
        val joined = normalizedTexts.joinToString(" ")

        if (containsForbiddenKeyword(joined)) return false

        return normalizedTexts.any { line ->
            containsCacheKeyword(line) && (
                line.contains("?") ||
                    line.contains("¿") ||
                    containsClearVerb(line) ||
                    line.contains("confirm") ||
                    line.contains("seguro") ||
                    line.contains("sure")
                )
        }
    }

    fun isPositiveDialogConfirmButton(
        text: String?,
        contentDescription: String?,
        viewIdResourceName: String?,
    ): Boolean {
        val normText = normalizeText(text)
        val normDesc = normalizeText(contentDescription)
        val combined = listOf(normText, normDesc).filter { it.isNotEmpty() }.joinToString(" ")
        if (containsForbiddenKeyword(combined)) return false

        val viewId = viewIdResourceName?.lowercase().orEmpty()
        if (viewId == "android:id/button1" || viewId.endsWith(":id/button1")) {
            return true
        }
        return POSITIVE_DIALOG_LABELS.any { label ->
            normText == label || normDesc == label
        }
    }

    fun isForceStopButton(
        text: String?,
        contentDescription: String?,
        viewIdResourceName: String?,
    ): Boolean {
        val normText = normalizeText(text)
        val normDesc = normalizeText(contentDescription)
        val combined = listOf(normText, normDesc).filter { it.isNotEmpty() }.joinToString(" ")
        val viewId = viewIdResourceName?.lowercase().orEmpty()

        if (containsForbiddenKeyword(combined) || containsUninstallOrDisableKeyword(combined)) {
            return false
        }

        val matchesLabel = FORCE_STOP_LABELS.any { label ->
            normText == label || normDesc == label || combined.contains(label)
        }
        if (matchesLabel) return true

        val matchesId = viewId.endsWith("force_stop") || viewId.endsWith("force_stop_button")
        return matchesId && (combined.isEmpty() || FORCE_STOP_DIALOG_CUES.any { combined.contains(it) })
    }

    fun isForceStopConfirmationDialog(windowTexts: List<String>): Boolean {
        if (windowTexts.isEmpty()) return false
        val normalizedTexts = windowTexts.map { normalizeText(it) }.filter { it.isNotEmpty() }
        if (normalizedTexts.isEmpty()) return false
        val joined = normalizedTexts.joinToString(" ")

        if (containsForbiddenKeyword(joined) || containsUninstallOrDisableKeyword(joined)) {
            return false
        }

        return normalizedTexts.any { line ->
            FORCE_STOP_DIALOG_CUES.any { cue -> line.contains(cue) }
        }
    }

    fun isPositiveForceStopConfirmButton(
        text: String?,
        contentDescription: String?,
        viewIdResourceName: String?,
    ): Boolean {
        val normText = normalizeText(text)
        val normDesc = normalizeText(contentDescription)
        val combined = listOf(normText, normDesc).filter { it.isNotEmpty() }.joinToString(" ")
        if (containsForbiddenKeyword(combined) || containsUninstallOrDisableKeyword(combined)) {
            return false
        }

        val viewId = viewIdResourceName?.lowercase().orEmpty()
        if (viewId == "android:id/button1" || viewId.endsWith(":id/button1")) {
            return true
        }
        return POSITIVE_DIALOG_LABELS.any { normText == it || normDesc == it } ||
            FORCE_STOP_LABELS.any { normText == it || normDesc == it }
    }

    fun isBlueCleanLabel(texts: List<String>, appName: String = "BlueClean"): Boolean {
        val normApp = normalizeText(appName)
        return texts.any { raw ->
            val norm = normalizeText(raw)
            norm.contains("blueclean") || (normApp.isNotEmpty() && norm.contains(normApp))
        }
    }

    fun isRecentsSystemControlText(text: String?): Boolean {
        val norm = normalizeText(text)
        if (norm.isEmpty()) return false
        return RECENTS_SYSTEM_CONTROLS.any { control ->
            norm == control || norm.contains(control)
        }
    }

    fun isRecentsEmptyMessage(windowTexts: List<String>): Boolean {
        return windowTexts.any { raw ->
            val norm = normalizeText(raw)
            RECENTS_EMPTY_MESSAGES.any { msg -> norm.contains(msg) }
        }
    }

    fun isTaskDismissButton(
        text: String?,
        contentDescription: String?,
        viewIdResourceName: String?,
    ): Boolean {
        val normText = normalizeText(text)
        val normDesc = normalizeText(contentDescription)
        val combined = listOf(normText, normDesc).filter { it.isNotEmpty() }.joinToString(" ")
        val viewId = viewIdResourceName?.lowercase().orEmpty()

        if (isRecentsSystemControlText(combined) ||
            combined.contains("blueclean") ||
            containsForbiddenKeyword(combined)
        ) {
            return false
        }

        val matchesId = viewId.endsWith("dismiss") ||
            viewId.endsWith("dismiss_task") ||
            viewId.endsWith("clear_task") ||
            viewId.endsWith("close_task") ||
            viewId.endsWith("btn_close") ||
            viewId.endsWith("close_button")
        if (matchesId) return true

        return TASK_DISMISS_LABELS.any { label ->
            normText == label || normDesc == label
        }
    }

    private fun containsUninstallOrDisableKeyword(normalized: String): Boolean {
        if (normalized.isEmpty()) return false
        return UNINSTALL_OR_DISABLE_PATTERNS.any { regex -> regex.containsMatchIn(normalized) }
    }

    private fun containsForbiddenKeyword(normalized: String): Boolean {
        if (normalized.isEmpty()) return false
        return FORBIDDEN_WORD_PATTERNS.any { regex -> regex.containsMatchIn(normalized) }
    }

    private fun containsCacheKeyword(normalized: String): Boolean {
        if (normalized.isEmpty()) return false
        return CACHE_KEYWORDS.any { keyword -> normalized.contains(keyword) }
    }

    private fun containsClearVerb(normalized: String): Boolean {
        if (normalized.isEmpty()) return false
        return CLEAR_VERBS.any { verb -> normalized.contains(verb) }
    }

    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val WHITESPACE_REGEX = Regex("\\s+")

    private val FORBIDDEN_WORD_PATTERNS = listOf(
        "datos",
        "data",
        "dados",
        "donnees",
        "daten",
        "dati",
        "dane",
        "danych",
        "veri",
        "verileri",
        "данные",
        "данных",
        "almacenamiento",
        "storage",
        "armazenamento",
        "stockage",
        "speicher",
        "speicherplatz",
        "archiviazione",
        "opslag",
        "depolama",
        "хранилище",
        "archivos",
        "files",
        "file",
        "arquivos",
        "fichiers",
        "dateien",
        "bestanden",
        "dosyalar",
        "pliki",
        "файлы",
        "administrar",
        "manage",
        "gerenciar",
        "gerer",
        "verwalten",
        "gestisci",
        "beheren",
        "yonet",
        "zarzadzaj",
        "управление",
    ).map { word ->
        Regex("(^|[^\\p{L}\\p{N}])${Regex.escape(word)}([^\\p{L}\\p{N}]|$)")
    }

    private val CACHE_KEYWORDS = listOf(
        "cache",
        "zwischenspeicher",
        "onbellegi",
        "onbellek",
        "pamiec podreczna",
        "кеш",
        "кэш",
    )

    private val CLEAR_VERBS = listOf(
        "borrar",
        "eliminar",
        "limpiar",
        "vaciar",
        "clear",
        "delete",
        "empty",
        "remove",
        "wipe",
        "limpar",
        "apagar",
        "excluir",
        "esvaziar",
        "vider",
        "effacer",
        "supprimer",
        "nettoyer",
        "leeren",
        "loschen",
        "svuota",
        "cancella",
        "elimina",
        "pulisci",
        "wissen",
        "legen",
        "temizle",
        "sil",
        "wyczysc",
        "usun",
        "очистить",
        "удалить",
    )

    private val POSITIVE_DIALOG_LABELS = listOf(
        "aceptar",
        "ok",
        "si",
        "yes",
        "confirmar",
        "confirm",
        "borrar",
        "limpiar",
        "eliminar",
        "clear",
        "delete",
        "limpar",
        "apagar",
        "vider",
        "effacer",
        "leeren",
        "loschen",
        "svuota",
        "cancella",
        "wissen",
        "temizle",
        "wyczysc",
        "очистить",
        "да",
    )

    private val TASK_DISMISS_LABELS = listOf(
        "cerrar",
        "descartar",
        "quitar",
        "dismiss",
        "close",
        "remove",
        "fechar",
        "fermer",
        "schliessen",
        "chiudi",
        "sluiten",
        "kapat",
        "zamknij",
        "закрыть",
    )

    private val RECENTS_SYSTEM_CONTROLS = listOf(
        "cerrar todo",
        "cerrar todas",
        "borrar todo",
        "limpiar todo",
        "clear all",
        "close all",
        "limpar tudo",
        "tout fermer",
        "alle schliessen",
        "chiudi tutto",
        "captura",
        "screenshot",
        "seleccionar",
        "select",
        "pantalla dividida",
        "split screen",
        "ventana flotante",
        "floating window",
        "informacion de la app",
        "app info",
        "bloquear",
        "lock",
        "anclar",
        "pin",
    )

    private val RECENTS_EMPTY_MESSAGES = listOf(
        "no hay elementos recientes",
        "sin elementos recientes",
        "sin aplicaciones recientes",
        "no hay apps recientes",
        "no recent items",
        "no recently used apps",
        "nenhum item recente",
        "aucun element recent",
        "keine aktuellen elemente",
        "nessun elemento recente",
    )

    private val UNINSTALL_OR_DISABLE_PATTERNS = listOf(
        "desinstalar",
        "uninstall",
        "desactivar",
        "inhabilitar",
        "disable",
        "desinstall",
        "deinstall",
        "disinstalla",
        "disattiva",
        "abrir",
        "open",
        "borrar",
        "delete",
        "eliminar",
    ).map { word ->
        Regex("(^|[^\\p{L}\\p{N}])${Regex.escape(word)}([^\\p{L}\\p{N}]|$)")
    }

    private val FORCE_STOP_LABELS = listOf(
        "forzar detencion",
        "forzar la detencion",
        "detener aplicacion",
        "detener app",
        "force stop",
        "stop app",
        "forcar parada",
        "forcar interrupcao",
        "forcer l'arret",
        "forcer larret",
        "beenden erzwingen",
        "stopp erzwingen",
        "interruzione forzata",
        "arresto forzato",
        "termina app",
        "gedwongen stoppen",
        "durmaya zorla",
        "wymus zatrzymanie",
        "принудительно остановить",
        "остановить",
    )

    private val FORCE_STOP_DIALOG_CUES = listOf(
        "forzar",
        "detencion",
        "force stop",
        "misbehave",
        "forcar parada",
        "forcar interrupcao",
        "forcer",
        "beenden erzwingen",
        "stopp erzwingen",
        "interruzione",
        "arresto forzato",
        "gedwongen",
        "durmaya",
        "wymus",
        "остановить",
    )

    private val CLEAR_CACHE_LABELS = listOf(
        // Spanish
        "borrar cache",
        "eliminar cache",
        "limpiar cache",
        "vaciar cache",
        "borrar el cache",
        "eliminar el cache",
        "borrar memoria cache",
        "eliminar memoria cache",
        "limpiar memoria cache",
        // English
        "clear cache",
        "delete cache",
        "empty cache",
        "remove cache",
        "wipe cache",
        // Portuguese
        "limpar cache",
        "apagar cache",
        "excluir cache",
        "esvaziar cache",
        // French
        "vider le cache",
        "effacer le cache",
        "supprimer le cache",
        "nettoyer le cache",
        // German
        "cache leeren",
        "cache loschen",
        "zwischenspeicher leeren",
        "zwischenspeicher loschen",
        // Italian
        "svuota cache",
        "cancella cache",
        "elimina cache",
        "pulisci cache",
        // Dutch
        "cache wissen",
        "cache legen",
        // Turkish
        "onbellegi temizle",
        "onbellegi sil",
        // Polish
        "wyczysc pamiec podreczna",
        "usun pamiec podreczna",
        // Russian
        "очистить кеш",
        "очистить кэш",
        "удалить кеш",
        "удалить кэш",
    )

    private val STORAGE_ROW_LABELS = listOf(
        // Spanish (AOSP, Pixel, Samsung One UI, MIUI/HyperOS, ColorOS, EMUI)
        "almacenamiento y cache",
        "almacenamiento",
        "uso de almacenamiento",
        "espacio de almacenamiento",
        "almacenamiento interno",
        "memoria y cache",
        // English
        "storage & cache",
        "storage and cache",
        "storage usage",
        "storage space",
        "app storage",
        "internal storage",
        "memory & cache",
        "storage",
        // Portuguese
        "armazenamento e cache",
        "uso de armazenamento",
        "espaco de armazenamento",
        "memoria e cache",
        "armazenamento",
        // French
        "stockage et cache",
        "espace de stockage",
        "stockage interne",
        "stockage",
        // German
        "speicher und cache",
        "speicherplatz",
        "interner speicher",
        "speicher",
        // Italian
        "spazio di archiviazione e cache",
        "archiviazione e cache",
        "spazio di archiviazione",
        "memoria e cache",
        "archiviazione",
        // Dutch
        "opslag en cache",
        "opslaggebruik",
        "opslag",
        // Turkish
        "depolama ve onbellek",
        "depolama alani",
        "depolama",
        // Polish
        "pamiec wewnetrzna i podreczna",
        "pamiec i cache",
        "pamiec wewnetrzna",
        // Russian
        "хранилище и кэш",
        "память и кэш",
        "хранилище",
    )
}
