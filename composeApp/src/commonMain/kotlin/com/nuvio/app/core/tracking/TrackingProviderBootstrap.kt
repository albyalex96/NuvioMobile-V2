package com.nuvio.app.core.tracking

import com.nuvio.app.features.anilist.AniListAuthRepository
import com.nuvio.app.features.anilist.AniListTrackingLibraryProvider
import com.nuvio.app.features.kitsu.KitsuAuthRepository
import com.nuvio.app.features.kitsu.KitsuTrackingLibraryProvider
import com.nuvio.app.features.mal.MalAuthRepository
import com.nuvio.app.features.mal.MalTrackingLibraryProvider
import com.nuvio.app.features.mal.MalTrackingWrites
import com.nuvio.app.features.simkl.SimklAuthRepository
import com.nuvio.app.features.simkl.SimklMutationRepository
import com.nuvio.app.features.simkl.SimklLibraryRepository
import com.nuvio.app.features.simkl.SimklProgressRepository
import com.nuvio.app.features.simkl.SimklRatings
import com.nuvio.app.features.simkl.SimklTrackingLibraryProvider
import com.nuvio.app.features.simkl.SimklTrackingProgressProvider
import com.nuvio.app.features.simkl.SimklWatchedSyncAdapter
import com.nuvio.app.features.simkl.SimklSyncRepository
import com.nuvio.app.features.tracking.TrackingProviderRegistry
import com.nuvio.app.features.mdblist.MdbListTracker
import com.nuvio.app.features.trakt.TraktAuthRepository
import com.nuvio.app.features.trakt.TraktScrobbleRepository
import com.nuvio.app.features.trakt.TraktTrackingLibraryProvider
import com.nuvio.app.features.trakt.TraktTrackingProgressProvider
import com.nuvio.app.features.watching.sync.TraktWatchedSyncAdapter
import com.nuvio.app.features.wetrakr.WeTrakrAuthRepository
import com.nuvio.app.features.wetrakr.WeTrakrTrackingLibraryProvider

fun ensureTrackingProvidersRegistered() {
    MdbListTracker.register()
    TraktAuthRepository.descriptor
    TraktScrobbleRepository.ensureRegistered()
    SimklAuthRepository.descriptor
    SimklSyncRepository.state
    SimklLibraryRepository.uiState
    SimklProgressRepository.uiState
    SimklMutationRepository.ensureRegistered()
    MalAuthRepository.descriptor
    MalTrackingWrites.ensureRegistered()
    TrackingProviderRegistry.registerLibraryProvider(MalTrackingLibraryProvider)
    KitsuAuthRepository.descriptor
    TrackingProviderRegistry.registerLibraryProvider(KitsuTrackingLibraryProvider)
    AniListAuthRepository.descriptor
    TrackingProviderRegistry.registerLibraryProvider(AniListTrackingLibraryProvider)
    WeTrakrAuthRepository.descriptor
    TrackingProviderRegistry.registerLibraryProvider(WeTrakrTrackingLibraryProvider)
    TrackingProviderRegistry.registerLibraryProvider(TraktTrackingLibraryProvider)
    TrackingProviderRegistry.registerLibraryProvider(SimklTrackingLibraryProvider)
    TrackingProviderRegistry.registerWatchedProvider(TraktWatchedSyncAdapter)
    TrackingProviderRegistry.registerWatchedProvider(SimklWatchedSyncAdapter)
    TrackingProviderRegistry.registerProgressProvider(TraktTrackingProgressProvider)
    TrackingProviderRegistry.registerProgressProvider(SimklTrackingProgressProvider)
    TrackingProviderRegistry.registerRatingProvider(SimklRatings)
}
