package com.stash.feature.search

import androidx.lifecycle.SavedStateHandle
import com.stash.core.data.home.MoodsRepository
import com.stash.core.data.prefs.StreamingPreference
import com.stash.core.media.PlayerRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class AndroidMoodViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    moods: MoodsRepository,
    streamingPreference: StreamingPreference,
    playerRepository: PlayerRepository,
) : MoodViewModel(savedStateHandle, moods, streamingPreference, playerRepository)
