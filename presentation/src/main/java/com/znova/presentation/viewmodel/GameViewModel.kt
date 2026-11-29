package com.znova.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.znova.engine.core.ActivityId
import com.znova.engine.core.ChoiceId
import com.znova.engine.core.LegacyId
import com.znova.engine.core.NpcId
import com.znova.engine.life.CommandResult
import com.znova.engine.life.InteractKind
import com.znova.engine.life.LifeSimEngine
import com.znova.engine.life.LifeView
import com.znova.engine.life.PlayerCommand
import com.znova.engine.meta.LifeSetup
import com.znova.engine.meta.MetaProfile
import com.znova.engine.state.LifeState
import com.znova.presentation.model.LegacyOption
import com.znova.presentation.model.SummaryUi
import com.znova.presentation.model.toLegacyOptions
import com.znova.presentation.model.toUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

/** Coordinates laboratory, life and summary screens. All rules live in [LifeSimEngine]. */
@HiltViewModel
class GameViewModel
@Inject
constructor(
    private val engine: LifeSimEngine,
) : ViewModel() {
    enum class Screen { LABORATORY, LIFE, SUMMARY, MAP }

    data class UiState(
        val screen: Screen = Screen.LABORATORY,
        val meta: MetaProfile = MetaProfile(),
        val legacies: List<LegacyOption> = emptyList(),
        val selectedLegacies: Set<LegacyId> = emptySet(),
        val seed: Long = 0L,
        val life: LifeState? = null,
        val view: LifeView? = null,
        val error: String? = null,
        val summary: SummaryUi? = null,
        val playing: Boolean = false,
        val speed: Int = 1,
    )

    private val _state = MutableStateFlow(laboratoryState(MetaProfile()))
    val state: StateFlow<UiState> = _state.asStateFlow()


    fun toggleLegacy(id: LegacyId) =
        _state.update { s ->
            val next =
                when {
                    id in s.selectedLegacies -> s.selectedLegacies - id
                    s.selectedLegacies.size < MAX_LEGACIES -> s.selectedLegacies + id
                    else -> s.selectedLegacies
                }
            s.copy(selectedLegacies = next)
        }

    fun rerollSeed() = _state.update { it.copy(seed = Random.nextLong()) }

    fun startLife() {
        pause()
        val s = _state.value
        val setup = LifeSetup(
            s.seed,
            legacies = s.selectedLegacies.toList(),
            scenario = "young_adult"
        )
        _state.update { it.copy(summary = null) }
        show(engine.start(setup, s.meta))
    }

    fun backToLaboratory() = _state.update { laboratoryState(it.meta) }

    fun nextMonth() {
        val life = _state.value.life ?: return
        show(engine.tick(life).state)
    }

    private var playJob: Job? = null

    fun togglePlay() {
        if (playJob?.isActive == true) pause() else play()
    }

    fun cycleSpeed() {
        _state.update {
            it.copy(speed = if (it.speed >= 4) 1 else it.speed * 2)
        }
    }

    fun pause() {
        playJob?.cancel()
        playJob = null
        _state.update { it.copy(playing = false) }
    }

    private fun play() {
        _state.update { it.copy(playing = true) }

        playJob = viewModelScope.launch {
            while (isActive) {
                val life = _state.value.life ?: break
                val t = engine.tick(life)
                show(t.state)

                if (!t.advanced || t.stop != null || t.state.ending != null) break

                delay((TICK_MS / _state.value.speed).milliseconds)
            }

            _state.update { it.copy(playing = false) }
        }
    }


    fun start(activity: ActivityId, opportunity: String? = null) =
        exec(PlayerCommand.Start(activity, opportunity))

    fun drop(pursuit: String) = exec(PlayerCommand.Drop(pursuit))

    fun replace(pursuit: String, activity: ActivityId, opportunity: String? = null) =
        exec(PlayerCommand.Replace(pursuit, activity, opportunity))

    fun talk(npc: NpcId) = exec(PlayerCommand.Interact(npc, InteractKind.TALK))

    fun interact(npc: NpcId, kind: InteractKind) = exec(PlayerCommand.Interact(npc, kind))

    fun resolve(decision: String, choice: String) =
        exec(PlayerCommand.Resolve(decision, ChoiceId(choice)))

    fun dismissIntent() = exec(PlayerCommand.DismissIntent)


    fun openMap() = _state.update { it.copy(screen = Screen.MAP) }

    fun closeMap() =
        _state.update {
            it.copy(
                screen =
                    when {
                        it.summary != null -> Screen.SUMMARY
                        it.life != null -> Screen.LIFE
                        else -> Screen.LABORATORY
                    },
            )
        }


    private fun exec(cmd: PlayerCommand) {
        pause()
        val life = _state.value.life ?: return
        when (val r = engine.execute(life, cmd)) {
            is CommandResult.Ok -> show(r.state)
            is CommandResult.Rejected ->
                _state.update { it.copy(error = "${r.reason}${r.detail?.let { d -> ": $d" }.orEmpty()}") }
        }
    }

    private fun show(life: LifeState) {
        if (life.ending != null) {
            finish(life)
        } else {
            _state.update {
                it.copy(screen = Screen.LIFE, life = life, view = engine.view(life), error = null)
            }
        }
    }

    private fun finish(life: LifeState) {
        val result = engine.conclude(_state.value.meta, life)
        _state.update {
            it.copy(
                screen = Screen.SUMMARY,
                meta = result.meta,
                life = life,
                view = null,
                error = null,
                summary = result.toUi(life),
            )
        }
    }

    private fun laboratoryState(meta: MetaProfile) =
        UiState(
            screen = Screen.LABORATORY,
            meta = meta,
            legacies = engine.laboratory(meta).toLegacyOptions(),
            seed = Random.nextLong(),
        )

    companion object {
        const val MAX_LEGACIES = 3
        const val MAX_RUN_MONTHS = 120
        const val TICK_MS = 900L
    }
}
