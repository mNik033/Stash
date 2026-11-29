package com.stash.feature.search

import com.stash.core.data.home.MoodsRepository
import com.stash.core.data.prefs.HomeSectionsPreference
import com.stash.core.data.prefs.StreamingPreference
import com.stash.core.media.streaming.ConnectivityMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class AndroidMoodBrowseViewModel @Inject constructor(
    moods: MoodsRepository,
    streamingPreference: StreamingPreference,
    connectivity: ConnectivityMonitor,
    homeSections: HomeSectionsPreference,
) : DefaultMoodBrowseViewModel(moods, streamingPreference, connectivity, homeSections)
