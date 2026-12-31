package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.download.AdmDownloadEngine
import com.example.data.download.DownloadEngineHolder
import com.example.data.local.AdmDownloadEntity
import com.example.data.local.AdmRepository
import com.example.data.local.AdmSettingsDataStore
import com.example.data.local.AdmSiteProfileEntity
import com.example.data.local.AppDatabase
import com.example.data.model.AdmCategory
import com.example.data.model.AdmFormatters
import com.example.data.model.AdmLinkDraft
import com.example.data.model.AdmPostAction
import com.example.data.model.AdmSettings
import com.example.data.model.AdmSortDirection
import com.example.data.model.AdmSortOrder
import com.example.data.model.AdmStatusFilter
import com.example.data.model.AdmStrings
import com.example.data.model.AdmTimeFilter
import com.example.data.model.AdmViewTab
import com.example.data.model.AppLanguage
import com.example.data.model.DownloadStatus
import com.example.data.model.GlassSettings
import com.example.data.model.admStringsFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class AdmViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val repository = AdmRepository(database.admDownloadDao(), database.admSiteProfileDao())
    private val settingsStore = AdmSettingsDataStore(application)
    private val engine = DownloadEngineHolder.admDownloadEngine(application)

    private var currentLanguage: AppLanguage = AppLanguage.FA
    private fun s(): AdmStrings = admStringsFor(currentLanguage)

    private val sharedSettings = MutableStateFlow(GlassSettings())

    fun syncSharedSettings(shared: GlassSettings) {
        currentLanguage = shared.appLanguage
        sharedSettings.value = shared
    }

    /**
     * Effective ADM settings combining engine-only preferences from [AdmSettingsDataStore]
     * with the single source of truth global preferences from [GlassSettings].
     */
    val admSettings: StateFlow<AdmSettings> = combine(
        settingsStore.settingsFlow,
        sharedSettings
    ) { enginePrefs, shared ->
        enginePrefs.copy(
            wifiOnly = shared.wifiOnly,
            enableNotifications = shared.enableNotifications,
            autoCategorize = shared.autoCategorize,
            autoPasteClipboard = shared.autoDetectClipboard,
            baseSubfolder = shared.subfolderName.ifBlank { "idowanloder" },
            customFolderUri = shared.customFolderUri,
            customFolderName = shared.customFolderName
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AdmSettings())

    val downloads: StateFlow<List<AdmDownloadEntity>> = repository.allDownloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val siteProfiles: StateFlow<List<AdmSiteProfileEntity>> = repository.allProfiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            combine(settingsStore.settingsFlow, sharedSettings) { enginePrefs, shared ->
                enginePrefs.copy(
                    wifiOnly = shared.wifiOnly,
                    enableNotifications = shared.enableNotifications,
                    autoCategorize = shared.autoCategorize,
                    autoPasteClipboard = shared.autoDetectClipboard,
                    baseSubfolder = shared.subfolderName.ifBlank { "idowanloder" },
                    customFolderUri = shared.customFolderUri,
                    customFolderName = shared.customFolderName
                )
            }.collect { merged ->
                engine.updateSettingsSnapshot(merged)
            }
        }
    }

    private val _viewTab = MutableStateFlow(AdmViewTab.QUEUE)
    val viewTab: StateFlow<AdmViewTab> = _viewTab.asStateFlow()

    private val _categoryFilter = MutableStateFlow(AdmCategory.ALL)
    val categoryFilter: StateFlow<AdmCategory> = _categoryFilter.asStateFlow()

    private val _statusFilter = MutableStateFlow(AdmStatusFilter.ALL)
    val statusFilter: StateFlow<AdmStatusFilter> = _statusFilter.asStateFlow()

    private val _timeFilter = MutableStateFlow(AdmTimeFilter.ALL)
    val timeFilter: StateFlow<AdmTimeFilter> = _timeFilter.asStateFlow()

    private val _sortOrder = MutableStateFlow(AdmSortOrder.ORDER_DATE)
    val sortOrder: StateFlow<AdmSortOrder> = _sortOrder.asStateFlow()

    private val _sortDirection = MutableStateFlow(AdmSortDirection.DESC)
    val sortDirection: StateFlow<AdmSortDirection> = _sortDirection.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedIds: StateFlow<Set<Long>> = _selectedIds.asStateFlow()

    private val _showEditor = MutableStateFlow(false)
    val showEditor: StateFlow<Boolean> = _showEditor.asStateFlow()

    private val _editorDraft = MutableStateFlow(AdmLinkDraft())
    val editorDraft: StateFlow<AdmLinkDraft> = _editorDraft.asStateFlow()

    private val _isProbing = MutableStateFlow(false)
    val isProbing: StateFlow<Boolean> = _isProbing.asStateFlow()

    private val _deviceFreeBytes = MutableStateFlow(AdmFormatters.getDeviceFreeBytes())
    val deviceFreeBytes: StateFlow<Long> = _deviceFreeBytes.asStateFlow()

    private val _showLeftMenuDrawer = MutableStateFlow(false)
    val showLeftMenuDrawer: StateFlow<Boolean> = _showLeftMenuDrawer.asStateFlow()

    private val _showRightFilterDrawer = MutableStateFlow(false)
    val showRightFilterDrawer: StateFlow<Boolean> = _showRightFilterDrawer.asStateFlow()

    private val _showSettingsSheet = MutableStateFlow(false)
    val showSettingsSheet: StateFlow<Boolean> = _showSettingsSheet.asStateFlow()

    private val _showProfilesSheet = MutableStateFlow(false)
    val showProfilesSheet: StateFlow<Boolean> = _showProfilesSheet.asStateFlow()

    private val _contextItem = MutableStateFlow<AdmDownloadEntity?>(null)
    val contextItem: StateFlow<AdmDownloadEntity?> = _contextItem.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _deleteFeedback = MutableSharedFlow<TabFeedbackEvent>(extraBufferCapacity = 8)
    val deleteFeedback: SharedFlow<TabFeedbackEvent> = _deleteFeedback.asSharedFlow()

    private var probeJob: Job? = null

    fun setViewTab(tab: AdmViewTab) {
        _viewTab.value = tab
    }

    fun setCategoryFilter(cat: AdmCategory) {
        _categoryFilter.value = cat
    }

    fun setStatusFilter(filter: AdmStatusFilter) {
        _statusFilter.value = filter
    }

    fun setTimeFilter(filter: AdmTimeFilter) {
        _timeFilter.value = filter
    }

    fun setSort(order: AdmSortOrder, direction: AdmSortDirection) {
        _sortOrder.value = order
        _sortDirection.value = direction
    }

    fun setSortOrder(order: AdmSortOrder) {
        _sortOrder.value = order
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setShowLeftMenuDrawer(show: Boolean) {
        if (show) _showRightFilterDrawer.value = false
        _showLeftMenuDrawer.value = show
    }

    fun setShowRightFilterDrawer(show: Boolean) {
        if (show) _showLeftMenuDrawer.value = false
        _showRightFilterDrawer.value = show
    }

    fun closeAllDrawers() {
        _showLeftMenuDrawer.value = false
        _showRightFilterDrawer.value = false
    }

    fun setShowSettingsSheet(show: Boolean) {
        _showSettingsSheet.value = show
    }

    fun setShowProfilesSheet(show: Boolean) {
        _showProfilesSheet.value = show
    }

    fun setContextItem(item: AdmDownloadEntity?) {
        _contextItem.value = item
    }

    fun toggleSelection(id: Long) {
        _selectedIds.update { set ->
            if (id in set) set - id else set + id
        }
    }

    fun selectAll(ids: List<Long>) {
        _selectedIds.value = ids.toSet()
    }

    fun invertSelection(ids: List<Long>) {
        val visibleSet = ids.toSet()
        _selectedIds.update { current ->
            val currentInVisible = current.intersect(visibleSet)
            visibleSet - currentInVisible
        }
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
    }

    fun deleteSelected() {
        val ids = _selectedIds.value.toList()
        if (ids.isEmpty()) return
        ids.forEach { engine.deleteDownload(it) }
        _selectedIds.value = emptySet()
        val label = if (ids.size > 1) "${ids.size} • ${s().msgDeleted}" else s().msgDeleted
        _deleteFeedback.tryEmit(TabFeedbackEvent(TabFeedbackType.DELETED, label))
        _messages.tryEmit(s().msgDeleted)
    }

    fun restartSelected() {
        val ids = _selectedIds.value.toList()
        if (ids.isEmpty()) return
        val settings = admSettings.value
        ids.forEach { engine.restartDownload(it, settings) }
        _messages.tryEmit(s().msgRestarted)
    }

    fun togglePauseSelected() {
        val ids = _selectedIds.value
        if (ids.isEmpty()) return
        val items = downloads.value.filter { it.id in ids }
        val anyRunning = items.any {
            it.status == DownloadStatus.DOWNLOADING.name || it.status == DownloadStatus.PENDING.name
        }
        val settings = admSettings.value
        items.forEach { entity ->
            if (anyRunning) {
                engine.pauseDownload(entity.id)
            } else if (entity.status != DownloadStatus.COMPLETED.name) {
                engine.enqueueAndMaybeStart(entity.id, startNow = true, settings = settings)
            }
        }
        _messages.tryEmit(if (anyRunning) s().msgPaused else s().msgStarted)
    }

    fun moveSelectedToTop() {
        val ids = _selectedIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val base = System.currentTimeMillis()
            ids.forEachIndexed { idx, id ->
                repository.updateQueueOrder(id, base + idx)
            }
        }
    }

    fun shareSelected() {
        val ids = _selectedIds.value
        val items = downloads.value.filter { it.id in ids }
        if (items.isEmpty()) return
        val text = if (items.size == 1) items.first().url else items.joinToString("\n") { it.url }
        shareLink(text, items.first().fileName)
    }

    fun openNewEditor(prefillUrl: String? = null) {
        val settings = admSettings.value
        _deviceFreeBytes.value = AdmFormatters.getDeviceFreeBytes()
        val clipboardUrl = if (prefillUrl.isNullOrBlank() && settings.autoPasteClipboard) {
            readValidClipboardUrl()
        } else null
        val url = (prefillUrl?.takeIf { it.isNotBlank() } ?: clipboardUrl).orEmpty()
        val inferredName = if (url.isNotBlank()) AdmFormatters.inferFileNameFromUrl(url) else ""
        val detectedCat = if (inferredName.isNotBlank()) AdmCategory.detect(inferredName) else AdmCategory.OTHERS

        _editorDraft.value = AdmLinkDraft(
            url = url,
            fileName = inferredName,
            category = detectedCat,
            threads = settings.threadsPerDownload,
            speedLimitKbps = settings.speedLimitKbps,
            preallocate = settings.preallocateFile,
            postAction = settings.defaultPostAction,
            customFolderUri = settings.customFolderUri,
            isFromClipboard = prefillUrl.isNullOrBlank() && !clipboardUrl.isNullOrBlank()
        )
        _showEditor.value = true

        if (url.isNotBlank()) {
            applySiteProfileIfPresent(url)
            probeCurrentDraft(showFeedback = false)
        }
    }

    fun openEditEditor(entity: AdmDownloadEntity) {
        _deviceFreeBytes.value = AdmFormatters.getDeviceFreeBytes()
        val cat = runCatching { AdmCategory.valueOf(entity.category) }.getOrDefault(AdmCategory.OTHERS)
        val post = runCatching { AdmPostAction.valueOf(entity.postAction) }.getOrDefault(AdmPostAction.NOTIFY_ONLY)
        _editorDraft.value = AdmLinkDraft(
            existingId = entity.id,
            url = entity.url,
            fileName = entity.fileName,
            category = cat,
            totalBytes = entity.totalBytes,
            supportsRange = entity.supportsRange,
            threads = entity.threads,
            speedLimitKbps = entity.speedLimitKbps,
            preallocate = entity.preallocate,
            userAgent = entity.userAgent,
            referer = entity.referer,
            scheduledTime = entity.scheduledTime,
            postAction = post,
            customFolderUri = entity.customFolderUri
        )
        _showEditor.value = true
    }

    fun dismissEditor() {
        probeJob?.cancel()
        _isProbing.value = false
        _showEditor.value = false
    }

    fun updateEditorDraft(transform: (AdmLinkDraft) -> AdmLinkDraft) {
        _editorDraft.update(transform)
    }

    fun pasteClipboardIntoEditor() {
        val url = readValidClipboardUrl()
        if (url.isNullOrBlank()) {
            _messages.tryEmit(s().msgInvalidUrl)
            return
        }
        val inferred = AdmFormatters.inferFileNameFromUrl(url)
        _editorDraft.update {
            it.copy(
                url = url,
                fileName = it.fileName.ifBlank { inferred },
                category = AdmCategory.detect(it.fileName.ifBlank { inferred }),
                isFromClipboard = true
            )
        }
        applySiteProfileIfPresent(url)
        probeCurrentDraft(showFeedback = true)
    }

    private fun applySiteProfileIfPresent(url: String) {
        val domain = AdmFormatters.extractDomain(url)
        if (domain.isBlank()) return
        viewModelScope.launch {
            val profile = repository.findProfile(domain) ?: return@launch
            val cat = runCatching { AdmCategory.valueOf(profile.category) }.getOrDefault(AdmCategory.OTHERS)
            _editorDraft.update { d ->
                d.copy(
                    userAgent = d.userAgent.ifBlank { profile.userAgent },
                    referer = d.referer.ifBlank { profile.referer },
                    threads = profile.threads.coerceIn(1, 9),
                    speedLimitKbps = profile.speedLimitKbps.coerceAtLeast(0),
                    category = if (cat != AdmCategory.ALL) cat else d.category
                )
            }
        }
    }

    fun probeCurrentDraft(showFeedback: Boolean = true) {
        val draft = _editorDraft.value
        val cleanUrl = draft.url.trim()
        if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) {
            if (showFeedback) _messages.tryEmit(s().msgInvalidUrl)
            return
        }
        probeJob?.cancel()
        probeJob = viewModelScope.launch {
            _isProbing.value = true
            _deviceFreeBytes.value = AdmFormatters.getDeviceFreeBytes()
            val result = engine.probeUrl(cleanUrl, draft.userAgent, draft.referer)
            _isProbing.value = false
            result.onSuccess { info ->
                _editorDraft.update { d ->
                    d.copy(
                        url = info.finalUrl,
                        fileName = if (d.existingId == null) info.fileName else d.fileName.ifBlank { info.fileName },
                        totalBytes = info.totalBytes.takeIf { it > 0L } ?: d.totalBytes,
                        supportsRange = info.supportsRange,
                        category = if (d.category == AdmCategory.OTHERS) info.category else d.category
                    )
                }
                if (showFeedback) _messages.tryEmit(s().msgProbeOk)
            }.onFailure {
                if (showFeedback) _messages.tryEmit(s().msgProbeFailed)
            }
        }
    }

    fun submitEditor(startNow: Boolean) {
        val draft = _editorDraft.value
        val cleanUrl = draft.url.trim()
        if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) {
            _messages.tryEmit(s().msgInvalidUrl)
            return
        }
        val settings = admSettings.value
        if (startNow && settings.wifiOnly && !engine.isOnWifi()) {
            _messages.tryEmit(s().msgWifiRequired)
        }

        val finalName = AdmFormatters.sanitizeFileName(
            draft.fileName.ifBlank { AdmFormatters.inferFileNameFromUrl(cleanUrl) }
        )
        val finalCat = if (draft.category == AdmCategory.ALL) {
            AdmCategory.detect(finalName)
        } else {
            draft.category
        }

        viewModelScope.launch {
            val existingId = draft.existingId
            if (existingId != null) {
                repository.updateMetadata(
                    id = existingId,
                    title = finalName,
                    url = cleanUrl,
                    fileName = finalName,
                    category = finalCat.name,
                    totalBytes = draft.totalBytes,
                    supportsRange = draft.supportsRange,
                    threads = draft.threads.coerceIn(1, 9),
                    speedLimitKbps = draft.speedLimitKbps.coerceAtLeast(0),
                    preallocate = draft.preallocate,
                    userAgent = draft.userAgent.trim(),
                    referer = draft.referer.trim(),
                    scheduledTime = draft.scheduledTime.trim(),
                    postAction = draft.postAction.name,
                    customFolderUri = draft.customFolderUri
                )
                if (startNow) {
                    engine.enqueueAndMaybeStart(existingId, startNow = true, settings = settings)
                    _messages.tryEmit(s().msgStarted)
                } else {
                    _messages.tryEmit(s().msgUpdated)
                }
            } else {
                val entity = AdmDownloadEntity(
                    title = finalName,
                    url = cleanUrl,
                    fileName = finalName,
                    category = finalCat.name,
                    mimeType = AdmFormatters.mimeForFileName(finalName),
                    savePathLabel = "Downloads/${AdmCategory.relativeFolder(settings.baseSubfolder, finalCat, settings.autoCategorize)}",
                    customFolderUri = draft.customFolderUri,
                    totalBytes = draft.totalBytes,
                    threads = draft.threads.coerceIn(1, 9),
                    speedLimitKbps = draft.speedLimitKbps.coerceAtLeast(0),
                    preallocate = draft.preallocate,
                    supportsRange = draft.supportsRange,
                    userAgent = draft.userAgent.trim(),
                    referer = draft.referer.trim(),
                    scheduledTime = draft.scheduledTime.trim(),
                    postAction = draft.postAction.name,
                    queueOrder = System.currentTimeMillis(),
                    status = if (startNow) DownloadStatus.PENDING.name else DownloadStatus.PAUSED.name
                )
                val newId = repository.insert(entity)
                if (startNow) {
                    _viewTab.value = AdmViewTab.QUEUE
                    engine.enqueueAndMaybeStart(newId, startNow = true, settings = settings)
                    _messages.tryEmit(s().msgStarted)
                } else {
                    _viewTab.value = AdmViewTab.QUEUE
                    _messages.tryEmit(s().msgAddedToQueue)
                }
            }
            _showEditor.value = false
        }
    }

    fun deleteFromEditor() {
        val id = _editorDraft.value.existingId ?: return
        engine.deleteDownload(id)
        _showEditor.value = false
        _deleteFeedback.tryEmit(TabFeedbackEvent(TabFeedbackType.DELETED, s().msgDeleted))
        _messages.tryEmit(s().msgDeleted)
    }

    fun onItemTap(entity: AdmDownloadEntity) {
        when (entity.status) {
            DownloadStatus.COMPLETED.name -> {
                val ok = engine.openDownload(entity)
                if (!ok) _messages.tryEmit(s().msgNoAppToOpen)
            }
            DownloadStatus.DOWNLOADING.name, DownloadStatus.PENDING.name -> {
                engine.pauseDownload(entity.id)
                _messages.tryEmit(s().msgPaused)
            }
            else -> {
                val settings = admSettings.value
                if (settings.wifiOnly && !engine.isOnWifi()) {
                    _messages.tryEmit(s().msgWifiRequired)
                    return
                }
                if (settings.stopOnLowBattery && engine.getBatteryPercent() <= settings.lowBatteryPercent) {
                    _messages.tryEmit(s().msgLowBatteryPaused)
                    return
                }
                engine.enqueueAndMaybeStart(entity.id, startNow = true, settings = settings)
                _messages.tryEmit(s().msgStarted)
            }
        }
    }

    fun restartItem(entity: AdmDownloadEntity) {
        engine.restartDownload(entity.id, admSettings.value)
        _messages.tryEmit(s().msgRestarted)
    }

    fun deleteItem(entity: AdmDownloadEntity) {
        engine.deleteDownload(entity.id)
        _selectedIds.update { it - entity.id }
        _deleteFeedback.tryEmit(TabFeedbackEvent(TabFeedbackType.DELETED, s().msgDeleted))
        _messages.tryEmit(s().msgDeleted)
    }

    fun moveToTop(entity: AdmDownloadEntity) {
        viewModelScope.launch {
            repository.updateQueueOrder(entity.id, System.currentTimeMillis())
        }
    }

    fun startAll() {
        engine.startAll(admSettings.value)
        _messages.tryEmit(s().msgAllStarted)
    }

    fun pauseAll() {
        engine.pauseAll()
        _messages.tryEmit(s().msgAllPaused)
    }

    fun clearAll() {
        downloads.value.forEach {
            engine.cleanupTempFiles(it.id)
            com.example.data.download.VideoThumbnailGenerator.deleteAdmThumb(getApplication(), it.id)
        }
        engine.pauseAll()
        viewModelScope.launch { repository.clearAll() }
        _selectedIds.value = emptySet()
        _deleteFeedback.tryEmit(TabFeedbackEvent(TabFeedbackType.CLEARED, s().msgCleared))
        _messages.tryEmit(s().msgCleared)
    }

    fun clearFailed() {
        downloads.value
            .filter { it.status == DownloadStatus.FAILED.name }
            .forEach { engine.cleanupTempFiles(it.id) }
        viewModelScope.launch { repository.deleteFailed() }
        _deleteFeedback.tryEmit(TabFeedbackEvent(TabFeedbackType.CLEARED, s().msgCleared))
        _messages.tryEmit(s().msgCleared)
    }

    fun clearCompleted() {
        downloads.value
            .filter { it.status == DownloadStatus.COMPLETED.name }
            .forEach { com.example.data.download.VideoThumbnailGenerator.deleteAdmThumb(getApplication(), it.id) }
        viewModelScope.launch { repository.deleteCompleted() }
        _deleteFeedback.tryEmit(TabFeedbackEvent(TabFeedbackType.CLEARED, s().msgCleared))
        _messages.tryEmit(s().msgCleared)
    }

    fun openFile(entity: AdmDownloadEntity) {
        if (!engine.openDownload(entity)) {
            _messages.tryEmit(s().msgNoAppToOpen)
        }
    }

    fun copyLink(url: String) {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return
        cm.setPrimaryClip(ClipData.newPlainText("adm_url", url))
        _messages.tryEmit(s().msgCopied)
    }

    fun shareLink(url: String, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, url)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { getApplication<Application>().startActivity(chooser) }
    }

    // ---- Settings mutations ----

    fun updateSettings(transform: (AdmSettings) -> AdmSettings) {
        viewModelScope.launch {
            settingsStore.update(transform)
        }
    }

    // ---- Site Profiles ----

    fun saveSiteProfile(
        domain: String,
        userAgent: String,
        referer: String,
        threads: Int,
        speedLimitKbps: Int,
        category: AdmCategory
    ) {
        val cleanDomain = domain.removePrefix("https://").removePrefix("http://")
            .substringBefore('/').removePrefix("www.").trim().lowercase()
        if (cleanDomain.isBlank()) return
        viewModelScope.launch {
            repository.upsertProfile(
                AdmSiteProfileEntity(
                    domain = cleanDomain,
                    userAgent = userAgent.trim(),
                    referer = referer.trim(),
                    threads = threads.coerceIn(1, 9),
                    speedLimitKbps = speedLimitKbps.coerceAtLeast(0),
                    category = category.name
                )
            )
            _messages.tryEmit(s().msgProfileSaved)
        }
    }

    fun deleteSiteProfile(domain: String) {
        viewModelScope.launch {
            repository.deleteProfile(domain)
            _deleteFeedback.tryEmit(TabFeedbackEvent(TabFeedbackType.DELETED, s().msgDeleted))
        }
    }

    // ---- Batch import TXT & Export JSON backup (via SAF zero-permission APIs) ----

    fun importLinksFromUri(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) {
                runCatching {
                    val text = app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: return@runCatching 0
                    val urlRegex = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
                    val urls = text.lines()
                        .flatMap { line -> urlRegex.findAll(line).map { it.value.trimEnd(',', ';', ')') } }
                        .distinct()
                    val settings = admSettings.value
                    urls.forEachIndexed { idx, url ->
                        val fname = AdmFormatters.inferFileNameFromUrl(url)
                        val cat = AdmCategory.detect(fname)
                        repository.insert(
                            AdmDownloadEntity(
                                title = fname,
                                url = url,
                                fileName = fname,
                                category = cat.name,
                                mimeType = AdmFormatters.mimeForFileName(fname),
                                savePathLabel = "Downloads/${AdmCategory.relativeFolder(settings.baseSubfolder, cat, settings.autoCategorize)}",
                                threads = settings.threadsPerDownload,
                                speedLimitKbps = settings.speedLimitKbps,
                                preallocate = settings.preallocateFile,
                                postAction = settings.defaultPostAction.name,
                                queueOrder = System.currentTimeMillis() - idx,
                                status = DownloadStatus.PAUSED.name
                            )
                        )
                    }
                    urls.size
                }.getOrDefault(-1)
            }
            if (count > 0) {
                _messages.tryEmit(s().msgImportedCount(count))
            } else {
                _messages.tryEmit(s().msgImportFailed)
            }
        }
    }

    fun exportBackupToUri(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val list = repository.getAllOnce()
                    val arr = JSONArray()
                    list.forEach { d ->
                        arr.put(
                            JSONObject().apply {
                                put("title", d.title)
                                put("url", d.url)
                                put("fileName", d.fileName)
                                put("category", d.category)
                                put("totalBytes", d.totalBytes)
                                put("status", d.status)
                                put("threads", d.threads)
                                put("speedLimitKbps", d.speedLimitKbps)
                            }
                        )
                    }
                    val root = JSONObject().apply {
                        put("version", 1)
                        put("exportedAt", System.currentTimeMillis())
                        put("downloads", arr)
                        put(
                            "settings",
                            JSONObject().apply {
                                val st = admSettings.value
                                put("simultaneous", st.simultaneousDownloads)
                                put("threads", st.threadsPerDownload)
                                put("speedLimitKbps", st.speedLimitKbps)
                                put("preallocate", st.preallocateFile)
                                put("wifiOnly", st.wifiOnly)
                                put("autoCategorize", st.autoCategorize)
                                put("schedulerEnabled", st.schedulerEnabled)
                                put("scheduleStart", st.scheduleStartTime)
                                put("scheduleStop", st.scheduleStopTime)
                            }
                        )
                    }
                    app.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                        it.write(root.toString(2))
                    } != null
                }.getOrDefault(false)
            }
            _messages.tryEmit(if (ok) s().msgExportedOk else s().msgExportFailed)
        }
    }

    // ---- Capture file download from the unified browser into the editor ----

    fun openCapturedDownloadInEditor(
        url: String,
        suggestedFileName: String? = null,
        totalBytes: Long = 0L,
        mimeType: String? = null,
        userAgent: String = "",
        referer: String = ""
    ) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) return
        val settings = admSettings.value
        _deviceFreeBytes.value = AdmFormatters.getDeviceFreeBytes()
        val fileName = AdmFormatters.sanitizeFileName(
            suggestedFileName?.takeIf { it.isNotBlank() } ?: AdmFormatters.inferFileNameFromUrl(cleanUrl)
        )
        val detectedCat = AdmCategory.detect(fileName, mimeType)

        _editorDraft.value = AdmLinkDraft(
            url = cleanUrl,
            fileName = fileName,
            category = detectedCat,
            totalBytes = totalBytes.coerceAtLeast(0L),
            threads = settings.threadsPerDownload,
            speedLimitKbps = settings.speedLimitKbps,
            preallocate = settings.preallocateFile,
            userAgent = userAgent.trim(),
            referer = referer.trim(),
            postAction = settings.defaultPostAction,
            customFolderUri = settings.customFolderUri,
            isFromClipboard = false
        )
        _viewTab.value = AdmViewTab.QUEUE
        _showEditor.value = true
        applySiteProfileIfPresent(cleanUrl)
        probeCurrentDraft(showFeedback = false)
    }

    private fun readValidClipboardUrl(): String? {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return null
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(getApplication())?.toString()?.trim()
            ?: return null
        return if (text.startsWith("http://", true) || text.startsWith("https://", true)) {
            text.substringBefore(' ').trim()
        } else null
    }
}
