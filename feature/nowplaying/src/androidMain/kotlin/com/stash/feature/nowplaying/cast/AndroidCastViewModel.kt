package com.stash.feature.nowplaying.cast

import com.stash.core.media.PlayerRepository
import com.stash.core.media.cast.AndroidBrowserOutputs
import com.stash.core.media.cast.CastDevices
import com.stash.core.media.computer.ComputerRemote
import com.stash.core.media.handoff.HandoffRestorer
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class AndroidCastViewModel @Inject constructor(
    devices: CastDevices,
    browsers: AndroidBrowserOutputs,
    computers: ComputerRemote,
    player: PlayerRepository,
    restorer: HandoffRestorer,
) : CastViewModel(devices, browsers, computers, player, restorer)
