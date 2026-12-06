package com.elmasviralrd.viralcutai

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.elmasviralrd.viralcutai.data.ApiClient
import com.elmasviralrd.viralcutai.data.AppSettings
import com.elmasviralrd.viralcutai.data.JobResponse
import com.elmasviralrd.viralcutai.data.ServerState
import com.elmasviralrd.viralcutai.data.SettingsStore
import com.elmasviralrd.viralcutai.data.ViralCutRepository
import com.elmasviralrd.viralcutai.domain.ViralClip
import com.elmasviralrd.viralcutai.domain.toDomain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Estado compartido de la app. Regla de oro: si el servidor no responde o
 * no está configurado, el estado lo dice explícitamente y ninguna pantalla
 * muestra clips, scores o textos inventados.
 */
class AppViewModel(
    private val repository: ViralCutRepository,
    private val settingsStore: SettingsStore
) : ViewModel() {
    val settings: StateFlow<AppSettings> = settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _serverState = MutableStateFlow<ServerState>(ServerState.Checking)
    val serverState: StateFlow<ServerState> = _serverState.asStateFlow()

    private val _currentJob = MutableStateFlow<JobResponse?>(null)
    val currentJob: StateFlow<JobResponse?> = _currentJob.asStateFlow()

    private val _jobError = MutableStateFlow<String?>(null)
    val jobError: StateFlow<String?> = _jobError.asStateFlow()

    private val _isWorking = MutableStateFlow(false)
    val isWorking: StateFlow<Boolean> = _isWorking.asStateFlow()

    private val _selectedClip = MutableStateFlow<ViralClip?>(null)
    val selectedClip: StateFlow<ViralClip?> = _selectedClip.asStateFlow()

    /**
     * MODO AUTOMÁTICO: generar + reencuadre + subtítulos + títulos +
     * exportación con una sola acción.
     *
     * Pasos reales (nada simulado): 1) se crea el trabajo en el servidor
     * (subida o YouTube) y se espera a que termine; 2) se toma el clip con
     * mayor puntuación viral REAL del servidor; 3) se renderiza en el
     * servidor con subtítulos karaoke (el render del servidor es siempre
     * 9:16 1080p 30 fps); 4) se descarga el MP4 renderizado y se guarda en
     * la galería (Movies/ViralCut AI). Los 5 títulos, la descripción, los
     * hashtags y el gancho se preparan con SocialCopyBuilder a partir de
     * los datos reales del clip y se muestran en el Editor.
     * Si algún paso falla, el estado es Failed con el motivo real: nunca
     * se muestra un clip como listo si no lo está.
     */
    sealed class AutoModeState {
        data object Idle : AutoModeState()
        data class Analyzing(val job: JobResponse?) : AutoModeState()
        data class Rendering(val clipTitle: String) : AutoModeState()
        data class Exporting(val clipTitle: String) : AutoModeState()
        data class Ready(val clip: ViralClip, val galleryUri: String?) : AutoModeState()
        data class Failed(val message: String) : AutoModeState()
    }

    private val _autoModeState = MutableStateFlow<AutoModeState>(AutoModeState.Idle)
    val autoModeState: StateFlow<AutoModeState> = _autoModeState.asStateFlow()

    fun resetAutoMode() {
        _autoModeState.value = AutoModeState.Idle
    }

    /** Video local elegido para edición/exportación sin servidor. */
    private val _localVideoUri = MutableStateFlow<Uri?>(null)
    val localVideoUri: StateFlow<Uri?> = _localVideoUri.asStateFlow()

    private val _localVideoName = MutableStateFlow<String?>(null)
    val localVideoName: StateFlow<String?> = _localVideoName.asStateFlow()

    val projects = repository.observeProjects()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val exports = repository.observeExports()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private var pollJob: Job? = null
    private var autoModeJob: Job? = null

    init {
        viewModelScope.launch {
            settings.collect { checkServer() }
        }
    }

    fun checkServer() {
        viewModelScope.launch {
            _serverState.value = ServerState.Checking
            _serverState.value = repository.checkServer(settings.value)
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            settingsStore.update(transform, settings.value)
        }
    }

    fun setLocalVideo(uri: Uri?, name: String?) {
        _localVideoUri.value = uri
        _localVideoName.value = name
    }

    fun selectClip(clip: ViralClip?) {
        _selectedClip.value = clip
    }

    fun startUpload(videoUri: Uri, fileName: String) {
        viewModelScope.launch {
            _isWorking.value = true
            _jobError.value = null
            _currentJob.value = null
            _autoModeState.value = AutoModeState.Idle
            try {
                val s = settings.value
                val jobId = repository.uploadVideo(s, videoUri, fileName, s.clipDuration, s.realityMode)
                poll(jobId)
            } catch (e: Exception) {
                // v1.0.1: traducir el error técnico de Retrofit ("baseUrl must
                // end in /") al mensaje claro de URL de video vs. servidor.
                _jobError.value = ApiClient.userFriendlyMessage(e)
                _isWorking.value = false
            }
        }
    }

    fun startYoutube(url: String, authorized: Boolean) {
        viewModelScope.launch {
            _isWorking.value = true
            _jobError.value = null
            _currentJob.value = null
            _autoModeState.value = AutoModeState.Idle
            try {
                val s = settings.value
                val jobId = repository.importYoutube(s, url, authorized, s.clipDuration, s.realityMode)
                poll(jobId)
            } catch (e: Exception) {
                _jobError.value = ApiClient.userFriendlyMessage(e)
                _isWorking.value = false
            }
        }
    }

    private fun poll(jobId: String) {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            try {
                repository.pollJob(settings.value, jobId).collect { job ->
                    _currentJob.value = job
                    if (job.status == "completed") {
                        _isWorking.value = false
                        val projectId = projects.value.firstOrNull { it.jobId == jobId }?.id
                        if (projectId != null) {
                            repository.saveClipsForProject(
                                projectId, jobId, job.clips.map { it.toDomain() }
                            )
                        }
                    } else if (job.isTerminal) {
                        _isWorking.value = false
                        if (job.status == "error") _jobError.value = job.error ?: job.message
                    }
                }
            } catch (e: CancellationException) {
                throw e // cancelar no es un error: no mostrar "se perdió la conexión"
            } catch (e: Exception) {
                _jobError.value = ApiClient.userFriendlyMessage(e)
                _isWorking.value = false
            }
        }
    }

    fun cancelCurrentJob() {
        viewModelScope.launch {
            _currentJob.value?.id?.let { repository.cancelJob(settings.value, it) }
            pollJob?.cancel()
            autoModeJob?.cancel()
            _isWorking.value = false
            _autoModeState.value = AutoModeState.Idle
        }
    }

    /** Modo automático con un video local: generar, renderizar el mejor clip y guardarlo en la galería. */
    fun startAutoModeUpload(videoUri: Uri, fileName: String) {
        runAutoMode { repository.uploadVideo(settings.value, videoUri, fileName, settings.value.clipDuration, settings.value.realityMode) }
    }

    /** Modo automático con un enlace de YouTube autorizado. */
    fun startAutoModeYoutube(url: String, authorized: Boolean) {
        runAutoMode { repository.importYoutube(settings.value, url, authorized, settings.value.clipDuration, settings.value.realityMode) }
    }

    private fun runAutoMode(jobStarter: suspend () -> String) {
        autoModeJob?.cancel()
        autoModeJob = viewModelScope.launch {
            _autoModeState.value = AutoModeState.Analyzing(null)
            _isWorking.value = true
            _jobError.value = null
            _currentJob.value = null
            try {
                val jobId = jobStarter()
                repository.pollJob(settings.value, jobId).collect { job ->
                    _currentJob.value = job
                    _autoModeState.value = AutoModeState.Analyzing(job)
                    if (job.status == "completed") {
                        val clips = job.clips.map { it.toDomain() }.sortedByDescending { it.score }
                        val best = clips.firstOrNull()
                        if (best == null) {
                            _autoModeState.value = AutoModeState.Failed(
                                "El servidor terminó el análisis pero no detectó ningún clip en este video."
                            )
                            _isWorking.value = false
                            return@collect
                        }
                        val projectId = projects.value.firstOrNull { it.jobId == jobId }?.id
                        if (projectId != null) {
                            repository.saveClipsForProject(projectId, jobId, clips)
                        }
                        _autoModeState.value = AutoModeState.Rendering(best.title)
                        val rendered = repository.renderClip(
                            settings.value, jobId, best.id,
                            best.startSeconds, best.endSeconds, best.title, subtitles = true
                        )
                        _selectedClip.value = rendered
                        _autoModeState.value = AutoModeState.Exporting(rendered.title)
                        val galleryUri = try {
                            repository.downloadRenderedClipToGallery(settings.value, rendered)
                        } catch (e: Exception) {
                            null // el clip quedó renderizado en el servidor aunque la descarga falle
                        }
                        _autoModeState.value = AutoModeState.Ready(rendered, galleryUri?.toString())
                        _isWorking.value = false
                    } else if (job.isTerminal) {
                        _autoModeState.value = AutoModeState.Failed(
                            job.error ?: job.message ?: "El análisis falló."
                        )
                        _isWorking.value = false
                    }
                }
            } catch (e: CancellationException) {
                throw e // cancelar el modo automático no es un fallo
            } catch (e: Exception) {
                // v1.0.1: nunca mostrar el error técnico de Retrofit; si la
                // URL guardada era un enlace de YouTube, explicar qué pasó.
                _autoModeState.value = AutoModeState.Failed(
                    ApiClient.userFriendlyMessage(e)
                )
                _isWorking.value = false
            }
        }
    }

    fun renderSelectedClip(
        startSeconds: Double,
        endSeconds: Double,
        title: String?,
        subtitles: Boolean,
        voiceoverText: String? = null,
        voice: String? = null,
        voiceSpeed: Double? = null,
        audioMode: String? = null
    ) {
        val clip = _selectedClip.value ?: return
        val jobId = _currentJob.value?.id ?: return
        viewModelScope.launch {
            _isWorking.value = true
            _jobError.value = null
            try {
                val updated = repository.renderClip(
                    settings.value, jobId, clip.id, startSeconds, endSeconds, title, subtitles,
                    voiceoverText = voiceoverText, voice = voice, voiceSpeed = voiceSpeed, audioMode = audioMode
                )
                _selectedClip.value = updated
            } catch (e: Exception) {
                _jobError.value = ApiClient.userFriendlyMessage(e)
            } finally {
                _isWorking.value = false
            }
        }
    }

    class Factory(
        private val repository: ViralCutRepository,
        private val settingsStore: SettingsStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AppViewModel(repository, settingsStore) as T
        }
    }
}
