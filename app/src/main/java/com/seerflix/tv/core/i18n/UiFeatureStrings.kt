package com.seerflix.tv.core.i18n

/** Feature-specific localization defaults, inherited by UiStrings to retain existing call sites. */
abstract class UiFeatureStrings {
    // Phase 3 (0.9.3): Live TV EPG Grid, DVR options, Channel Switcher, OLED Screensaver, Cinema Intros & Theme Songs
    var liveViewList: String = "List"
        internal set
    var liveViewGrid: String = "TV Guide"
        internal set
    var liveFilterAll: String = "All"
        internal set
    var liveFilterFavorites: String = "Favorites"
        internal set
    var liveFilterMovies: String = "Movies"
        internal set
    var liveFilterSports: String = "Sports"
        internal set
    var liveFilterNews: String = "News"
        internal set
    var liveFilterKids: String = "Kids"
        internal set
    var liveFilterEmpty: String = "No channels match this filter"
        internal set
    var liveFavoriteAdd: String = "Favorite Channel"
        internal set
    var liveFavoriteRemove: String = "Remove Favorite"
        internal set
    var liveGridEarlier: String = "Earlier"
        internal set
    var liveGridNow: String = "Now"
        internal set
    var liveGridLater: String = "Later"
        internal set
    var liveNoProgramData: String = "No guide data"
        internal set
    var playerChannels: String = "Channels"
        internal set
    var playerChannelsTitle: String = "Live Channels"
        internal set
    var liveTabGuide: String = "Guide"
        internal set
    var liveTabOnNow: String = "On Now"
        internal set
    var liveFilterRecent: String = "Recent"
        internal set
    var liveJumpPrimeTime: String = "Tonight"
        internal set
    var liveJumpTomorrow: String = "Tomorrow"
        internal set
    var liveBadgeLive: String = "LIVE"
        internal set
    var liveBadgeNew: String = "NEW"
        internal set
    var liveMinutesLeft: String = "%d min left"
        internal set
    var liveStartsIn: String = "Starts in %d min"
        internal set
    var liveStartsAt: String = "Starts %s"
        internal set
    var liveHintGuide: String = "OK: Watch  •  Hold OK: Details & favorite"
        internal set
    var liveSectionRecent: String = "Recently Watched"
        internal set
    var liveSectionFavorites: String = "Favorite Channels"
        internal set
    var liveSectionSports: String = "Sports On Now"
        internal set
    var liveSectionMovies: String = "Movies On Now"
        internal set
    var liveSectionNews: String = "News On Now"
        internal set
    var liveSectionKids: String = "Kids On Now"
        internal set
    var liveSectionAll: String = "All Channels"
        internal set
    var liveNextAt: String = "Next: %1\$s · %2\$s"
        internal set
    var liveChannelsShort: String = "%d channels"
        internal set
    var liveNoChannelNumber: String = "No channel %s"
        internal set
    var playerPreviousChannel: String = "Previous Channel"
        internal set
    var playerCinemaIntroBadge: String = "Cinema Intro"
        internal set
    var playerSkipCinemaIntro: String = "Skip Intro"
        internal set
    var settingsLivingRoomSection: String = "Living Room"
        internal set
    var settingsScreensaverTitle: String = "OLED Screensaver"
        internal set
    var settingsScreensaverMinutes: String = "%dm"
        internal set
    var settingsCinemaIntrosTitle: String = "Cinema Intros"
        internal set
    var settingsCinemaIntrosDesc: String = "Play Jellyfin pre-roll intros before starting a movie from the beginning."
        internal set
    var settingsThemeSongsTitle: String = "Theme Songs"
        internal set
    var settingsThemeSongsDesc: String = "Softly play ambient theme music on movie and TV show details pages."
        internal set
    var screensaverWakeHint: String = "Press any key to wake"
        internal set
    var playerSkipCredits: String = "Skip Credits"
        internal set
    var playerSkipCommercial: String = "Skip Ad Break"
        internal set
    var playerSkipPreview: String = "Skip Preview"
        internal set
    var playerSkippedCommercialUndo: String = "Skipped Ad Break • Undo"
        internal set
    var playerSkippedPreviewUndo: String = "Skipped Preview • Undo"
        internal set
    var playerNightMode: String = "Night Mode · Dialogue Boost"
        internal set
    var playerNightModeHint: String =
        "Evens out loud scenes and quiet dialogue. Dolby and DTS sent to a receiver by passthrough are not " +
            "changed."
        internal set
    var searchRecent: String = "Recent Searches"
        internal set
    var searchClearRecent: String = "Clear"
        internal set
    var playerYoureWatching: String = "You're watching"
        internal set
    var playerPausedLabel: String = "Paused"
        internal set
    var playerMoreLikeThis: String = "More Like This"
        internal set
    var actionRateLike: String = "I Like This"
        internal set
    var actionRateDislike: String = "Not for Me"
        internal set
    var actionRateLiked: String = "Liked · Undo"
        internal set
    var actionRateDisliked: String = "Not for Me · Undo"
        internal set
    var detailsRatingSaved: String = "Thanks, we'll use this to pick titles for you."
        internal set
    var detailsRatingCleared: String = "Rating removed."
        internal set
    var detailsRatingFailed: String = "Couldn't save your rating: %s"
        internal set
    var settingsAutoSkipCommercialsTitle: String = "Skip ad breaks & previews automatically"
        internal set
    var settingsAccessibilitySection: String = "Accessibility"
        internal set
    var settingsAudioDescriptionTitle: String = "Prefer audio description"
        internal set
    var settingsAudioDescriptionDesc: String =
        "Plays the described-video audio track in your language when a title has one."
        internal set
    var settingsTextSizeTitle: String = "Text size"
        internal set
    var settingsReduceMotionTitle: String = "Reduce motion"
        internal set
    var settingsReduceMotionDesc: String =
        "No zoom on focused cards and buttons, and no moving trailer previews on Home."
        internal set
    var settingsHighContrastTitle: String = "High-contrast focus"
        internal set
    var settingsHighContrastDesc: String = "A thicker, bright yellow outline around whatever has focus."
        internal set
    var playerAutoSkipCommercials: String = "Skip ad breaks & previews"
        internal set
    var errorHttpAuthRequired: String =
        "Authentication required (HTTP %d) — re-sign in to your profile or add a Seerr API Key in Server Settings"
        internal set
    var errorHttpNotFound: String = "Media item not found on server (HTTP %d)"
        internal set
    var errorHttpAlreadyRequested: String = "This item has already been requested (HTTP %d)"
        internal set
    var errorHttpServer: String = "Server error (HTTP %d) — check that Jellyfin and Seerr are healthy"
        internal set

    // ---- Personalized discovery (0.9.8) ----
    var rowTraktRecommended: String = "Recommended for You on Trakt"
        internal set
    var settingsTraktTitle: String = "Connect Trakt"
        internal set
    var settingsTraktDesc: String = "Adds your personal Trakt recommendations to Home for this profile."
        internal set
    var settingsTraktConnected: String = "Connected. Press to disconnect."
        internal set
    var settingsTraktCode: String = "On your phone, go to %1\$s and enter %2\$s. Press to cancel."
        internal set
    var settingsTraktExpired: String = "The code expired. Press to try again."
        internal set
    var settingsTraktDenied: String = "Sign-in was declined."
        internal set
    var settingsTraktFailed: String = "Couldn't connect: %s"
        internal set
    var rowTopPicksFor: String = "Top Picks for %s"
        internal set
    var rowBecauseYouLiked: String = "Because you liked %s"
        internal set
    var rowUnwatchedInLibrary: String = "Unwatched in Your Library"
        internal set
    var rowHiddenGems: String = "Hidden Gems"
        internal set
    var rowForgottenInLibrary: String = "Added a While Ago, Never Started"
        internal set
    var rowShortTonight: String = "Short on Time? Movies Under 100 Minutes"
        internal set
    var rowPopularHousehold: String = "Popular in Your Household"
        internal set
    var rowDirectedBy: String = "Directed by %s"
        internal set
    var rowStarring: String = "Starring %s"
        internal set
    var rateTitle: String = "Rate"
        internal set
    var rateNotForMe: String = "Not for me"
        internal set
    var rateLike: String = "I like this"
        internal set
    var rateLove: String = "Love this!"
        internal set
    var rateClear: String = "Remove rating"
        internal set
    var actionNotInterested: String = "Not interested"
        internal set
    var rateSavedLike: String = "Thanks! You'll see more like %s."
        internal set
    var rateSavedLove: String = "Loved! %s will shape your Top Picks."
        internal set
    var rateSavedDislike: String = "Got it. You'll see less like %s."
        internal set
    var rateCleared: String = "Rating removed"
        internal set
    var rateFailed: String = "Couldn't save: %s"
        internal set
    var notInterestedFeedback: String = "%s won't be recommended anymore"
        internal set
    var settingsRecommendationsSection: String = "Recommendations"
        internal set
    var settingsPersonalRowOrderTitle: String = "Order Home rows by what I watch"
        internal set
    var settingsPersonalRowOrderDesc: String =
        "Rows you pick titles from move higher. Off when you set a custom order in Customize Home."
        internal set
    var settingsResetTasteTitle: String = "Reset recommendations"
        internal set
    var settingsResetTasteDesc: String = "Forget this profile's ratings, \"Not interested\" titles and row history."
        internal set
    var settingsResetTasteConfirm: String = "Press again to reset."
        internal set
    var settingsResetTasteDone: String = "Recommendations reset."
        internal set

    // ---- Request & Release Status Polish + Everyday UX (0.9.15) ----
    /** java.time pattern for a future release date in a different year (e.g. "May 12, 2027"). */
    var upcomingDateWithYearPattern: String = "MMM d, yyyy"
        internal set
    var statusNotReleasedYet: String = "Not Released Yet"
        internal set
    var statusNotReleasedWithDate: String = "Not Released Yet · %s"
        internal set
    var statusReleasesDate: String = "Releases %s"
        internal set
    var statusInTheaters: String = "In Theaters · Not on Streaming Yet"
        internal set
    var statusInTheatersWithDate: String = "In Theaters · Streaming %s"
        internal set
    var statusSearchingForDownload: String = "Searching for Download…"
        internal set
    var statusWaitingForApproval: String = "Waiting for Approval"
        internal set
    var statusWaitingApprovalWithDate: String = "Waiting for Approval · Releases %s"
        internal set
    var statusReadyToWatch: String = "Ready to Watch"
        internal set
    var statusReadyToWatch4k: String = "Ready to Watch (4K)"
        internal set
    var statusSomeEpisodesReady: String = "Some Episodes Ready"
        internal set
    var statusPartiallyReady: String = "Partially Ready"
        internal set
    var statusDeclined: String = "Declined"
        internal set
    var statusAirsDate: String = "Airs %s"
        internal set
    var statusComingSoon: String = "Coming Soon"
        internal set
    var statusRequestedWaitingRelease: String = "Requested · Waiting for Release"
        internal set
    var statusRequestedWaitingStreaming: String = "Requested · Waiting for Streaming"
        internal set
    var detailsTierSearching: String = "Searching for %s"
        internal set
    var detailsRequestForRelease: String = "Request for Release"
        internal set
    var detailsRequestMoreSeasons: String = "Request More Seasons"
        internal set
    var detailsRequestIntroUnreleased: String =
        "Not released yet (%s). Request it now and it'll be added automatically when it comes out."
        internal set
    var detailsRequestIntroUnreleasedNoDate: String =
        "This title isn't released yet. Request it now and it'll be added automatically when it comes out."
        internal set
    var detailsRequestIntroTheaters: String =
        "Currently in theaters. Request it now and it'll be added automatically when it comes to streaming."
        internal set
    var detailsRequestSentUnreleased: String = "Requested! It'll be added automatically when it releases."
        internal set
    var detailsAdvancedOptions: String = "Advanced Options"
        internal set
    var detailsHideAdvancedOptions: String = "Hide Advanced Options"
        internal set
    var detailsSelectAllMissing: String = "Missing Only"
        internal set
    var detailsSelectAllSeasons: String = "All Seasons"
        internal set
    var detailsEpisodePressToRequest: String = "Press OK to request"
        internal set
    var detailsAlreadyRequestedAirs: String = "Already requested — airs %s"
        internal set
    var detailsAlreadyRequestedSoon: String = "Already requested — coming soon"
        internal set
    var requestsEmptyDownloading: String = "Nothing is downloading right now."
        internal set
    var requestsEmptyPending: String = "No waiting requests right now."
        internal set
    var requestsEmptyAvailable: String = "None of your requested titles are ready yet."
        internal set
    var requestsShowAll: String = "Show All Requests"
        internal set
    var requestsOpenToWatch: String = "Open to Watch"
        internal set
    var requestsViewDetails: String = "View Details"
        internal set
    var searchMoviesAndShows: String = "Movies & TV Shows"
        internal set
    var searchNoResultsHint: String = "Try a different spelling or pick a category above."
        internal set
    var searchClearText: String = "Clear search"
        internal set
    var profileSelectHint: String = "Choose your profile to start watching"
        internal set
    var profileManageHint: String = "Choose a profile to edit its settings, language, or PIN"
        internal set

    var liveHideChannel: String = "Hide Channel"
        internal set
    var liveUnhideChannel: String = "Show Channel Again"
        internal set
    var liveFilterHidden: String = "Hidden channels (%d)"
        internal set
    var liveSearch: String = "Search"
        internal set
    var liveSearchHint: String = "Search shows, movies, teams or channels"
        internal set
    var liveSearchNoResults: String = "Nothing in the guide matches “%s”"
        internal set
    var liveSearchChannel: String = "Channel"
        internal set
    var liveRemindMe: String = "Remind Me"
        internal set
    var liveReminderCancel: String = "Cancel Reminder"
        internal set
    var liveReminderSet: String = "Reminder set for %s"
        internal set
    var liveReminderStartingNow: String = "Starting now"
        internal set
    var liveReminderDismiss: String = "Dismiss"
        internal set
    var liveMultiview: String = "Multiview"
        internal set
    var liveMultiviewAddChannel: String = "Add Channel"
        internal set
    var liveMultiviewFullScreen: String = "Watch Full Screen"
        internal set
    var liveMultiviewSwap: String = "Change Channel"
        internal set
    var liveMultiviewRemove: String = "Remove from Multiview"
        internal set
    var liveMultiviewPickTitle: String = "Choose a channel"
        internal set
    var liveMultiviewHint: String = "Sound follows the highlighted channel · OK for options · Back to exit"
        internal set
    var liveMultiviewTileError: String = "Couldn't play this channel"
        internal set
    var liveMultiviewRetry: String = "Retry"
        internal set
    var liveMultiviewLoading: String = "Tuning…"
        internal set

    var settingsLiveScoresTitle: String = "Live sports scores"
        internal set
    var settingsLiveScoresDesc: String =
        "Show the score of games on Live TV in the guide, the channel banner and Multiview. Scores come from " +
            "ESPN's public scoreboard."
        internal set

    // ---- IPTV (Xtream Codes) hub and player ----
    var iptvTitle: String = "IPTV"
        internal set
    var iptvSectionLive: String = "Live TV"
        internal set
    var iptvSectionMovies: String = "Movies"
        internal set
    var iptvSectionSeries: String = "Series"
        internal set
    var iptvSearchChannels: String = "Search channels"
        internal set
    var iptvSearchMovies: String = "Search movies"
        internal set
    var iptvSearchSeries: String = "Search series"
        internal set
    var iptvClearSearch: String = "Clear search"
        internal set
    var iptvRefresh: String = "Refresh"
        internal set
    var iptvAccount: String = "Account"
        internal set
    var iptvResultsFor: String = "Results for \"%s\""
        internal set
    var iptvLoadingFullList: String = "Getting the full list from your provider. This is only slow the first time."
        internal set
    var iptvLoadingFullListSearch: String =
        "Getting the full list from your provider to search it. This is only slow the first time."
        internal set
    var iptvHoldToFavorite: String = "Hold OK to add to Favorites"
        internal set
    var iptvHoldToRemove: String = "Hold OK to remove"
        internal set
    var iptvCatFavorites: String = "Favorites"
        internal set
    var iptvCatRecent: String = "Recently watched"
        internal set
    var iptvCatAllChannels: String = "All channels"
        internal set
    var iptvCatContinue: String = "Continue watching"
        internal set
    var iptvCatRecentlyAdded: String = "Recently added"
        internal set
    var iptvCatAllMovies: String = "All movies"
        internal set
    var iptvCatRecentlyUpdated: String = "Recently updated"
        internal set
    var iptvCatAllSeries: String = "All series"
        internal set
    var iptvEmptyFavChannels: String = "No favorite channels yet. Hold OK on a channel to add it."
        internal set
    var iptvEmptyRecentChannels: String = "Channels you watch show up here."
        internal set
    var iptvNoChannelsMatch: String = "No channels match \"%s\"."
        internal set
    var iptvNoChannelsInCategory: String = "No channels in this category."
        internal set
    var iptvEmptyContinueMovies: String = "Movies you start show up here."
        internal set
    var iptvEmptyFavMovies: String = "No favorite movies yet. Hold OK on a poster to add it."
        internal set
    var iptvNoMoviesMatch: String = "No movies match \"%s\"."
        internal set
    var iptvNoMoviesInCategory: String = "No movies in this category."
        internal set
    var iptvEmptyContinueEpisodes: String = "Episodes you start show up here."
        internal set
    var iptvEmptyFavSeries: String = "No favorite series yet. Hold OK on a poster to add it."
        internal set
    var iptvNoSeriesMatch: String = "No series match \"%s\"."
        internal set
    var iptvNoSeriesInCategory: String = "No series in this category."
        internal set
    var iptvFavorite: String = "Favorite"
        internal set
    var iptvCatchupDays: String = "Catch-up %d days"
        internal set
    var iptvLoadingGuide: String = "Loading guide…"
        internal set
    var iptvNoGuide: String = "No guide information for this channel."
        internal set
    var iptvNow: String = "NOW"
        internal set
    var iptvNext: String = "Next"
        internal set
    var iptvWatch: String = "Watch"
        internal set
    var iptvCatchup: String = "Catch-up"
        internal set
    var iptvAddFavorite: String = "Add to favorites"
        internal set
    var iptvRemoveFavorite: String = "Remove favorite"
        internal set
    var iptvResumeAt: String = "Resume %s"
        internal set
    var iptvPlay: String = "Play"
        internal set
    var iptvPlayFromStart: String = "Play from start"
        internal set
    var iptvLoadingDetails: String = "Loading details…"
        internal set
    var iptvDirector: String = "Director: %s"
        internal set
    var iptvCast: String = "Cast: %s"
        internal set
    var iptvOneSeason: String = "1 season"
        internal set
    var iptvSeasons: String = "%d seasons"
        internal set
    var iptvSeason: String = "Season %d"
        internal set
    var iptvContinueEpisode: String = "Continue S%1\$d E%2\$d"
        internal set
    var iptvPlayEpisode: String = "Play S%1\$d E%2\$d"
        internal set
    var iptvLoadingEpisodes: String = "Loading episodes…"
        internal set
    var iptvNoEpisodes: String = "Your provider has no episodes listed for this series."
        internal set
    var iptvRemoveContinueTitle: String = "Remove from Continue watching?"
        internal set
    var iptvRemove: String = "Remove"
        internal set
    var iptvCancel: String = "Cancel"
        internal set
    var iptvClose: String = "Close"
        internal set
    var iptvTryAgain: String = "Try again"
        internal set
    var iptvConnectTitle: String = "Connect your IPTV"
        internal set
    var iptvConnectDesc: String =
        "Enter the Xtream Codes details from your provider (server, username, password). You can also paste the " +
            "whole M3U link that has username= and password= in it."
        internal set
    var iptvServerAddress: String = "Server address"
        internal set
    var iptvUsername: String = "Username"
        internal set
    var iptvPassword: String = "Password"
        internal set
    var iptvUserAgent: String = "User-Agent (optional)"
        internal set
    var iptvUserAgentHint: String = "Only if your provider asks for one"
        internal set
    var iptvChecking: String = "Checking…"
        internal set
    var iptvSignIn: String = "Sign in"
        internal set
    var iptvAccountTitle: String = "IPTV account"
        internal set
    var iptvUser: String = "User: %s"
        internal set
    var iptvStatusExpires: String = "Status: %1\$s · Expires: %2\$s"
        internal set
    var iptvNever: String = "Never"
        internal set
    var iptvConnections: String = "Connections: %1\$d of %2\$d in use"
        internal set
    var iptvHideAdult: String = "Hide adult categories"
        internal set
    var iptvPreviewSetting: String = "Preview the highlighted channel"
        internal set
    var iptvPreviewSettingDesc: String =
        "Plays the channel you're on in the side panel of the channel list. Uses one of your line's connections."
        internal set
    var iptvHiddenCategories: String = "Hidden categories (%d)"
        internal set
    var iptvCategoryHint: String = "Hold OK on a category to move it to the top or hide it."
        internal set
    var iptvChangeLogin: String = "Change login"
        internal set
    var iptvSignOut: String = "Sign out of IPTV"
        internal set
    var iptvOn: String = "On"
        internal set
    var iptvOff: String = "Off"
        internal set
    var iptvExpiresInDays: String = "Subscription ends in %d days"
        internal set
    var iptvExpiresTomorrow: String = "Subscription ends tomorrow"
        internal set
    var iptvExpiresToday: String = "Subscription ends today"
        internal set
    var iptvConnectionsFull: String = "All %d connections in use"
        internal set
    var iptvSortDefault: String = "Default"
        internal set
    var iptvSortName: String = "A–Z"
        internal set
    var iptvSortNumber: String = "Number"
        internal set
    var iptvSortAdded: String = "Recently added"
        internal set
    var iptvSortRating: String = "Rating"
        internal set
    var iptvViewList: String = "List"
        internal set
    var iptvViewGuide: String = "Guide"
        internal set
    var iptvMoveToTop: String = "Move to top"
        internal set
    var iptvRemoveFromTop: String = "Remove from top"
        internal set
    var iptvHideCategory: String = "Hide category"
        internal set
    var iptvHiddenTitle: String = "Hidden categories"
        internal set
    var iptvHiddenEmpty: String = "No hidden categories."
        internal set
    var iptvHiddenHint: String = "OK to show a category again."
        internal set
    var iptvChannelNotFound: String = "No channel %d"
        internal set
    var iptvGuideNoInfo: String = "No guide information"
        internal set
    var iptvWatchNow: String = "Watch channel now"
        internal set
    var iptvWatchFromStart: String = "Watch from start"
        internal set
    var iptvOnNow: String = "On now"
        internal set
    var iptvLater: String = "Later"
        internal set
    var iptvCatchupTitle: String = "Catch-up · %s"
        internal set
    var iptvCatchupEmpty: String = "Your provider has no recordings for this channel right now."
        internal set
    var iptvCatchupLoading: String = "Loading recordings…"
        internal set
    var iptvCatchupFailed: String = "Couldn't load the recordings. Try again later."
        internal set
    var iptvToday: String = "Today"
        internal set
    var iptvYesterday: String = "Yesterday"
        internal set
    var iptvErrLoginRejected: String = "Login rejected"
        internal set
    var iptvErrWrongLogin: String = "Wrong username or password"
        internal set
    var iptvErrSubscription: String = "Subscription is %s"
        internal set
    var iptvErrCheckDetails: String = "Check the details you entered"
        internal set
    var iptvErrEnterServer: String = "Enter the server address from your provider"
        internal set
    var iptvErrEnterLogin: String = "Enter your username and password"
        internal set
    var iptvErrNotPanel: String = "The server didn't answer like an Xtream Codes panel"
        internal set
    var iptvErrUnknownHost: String = "Can't find that server. Check the address."
        internal set
    var iptvErrTimeout: String = "The server took too long to answer. Try again."
        internal set
    var iptvErrConnect: String = "Can't connect to the server. Check the address and port."
        internal set
    var iptvErrSsl: String = "Secure connection failed. Try http:// instead of https://."
        internal set
    var iptvErrGeneric: String = "Something went wrong"
        internal set
    var iptvErrNotSignedIn: String = "Not signed in to IPTV"
        internal set
    var iptvErrRefused: String = "Your provider refused the stream (login, expired line or too many connections)."
        internal set
    var iptvErrNoStream: String = "Your provider doesn't have this stream right now."
        internal set
    var iptvErrTooMany: String = "Too many connections on your IPTV line. Stop playback on another device and retry."
        internal set
    var iptvErrStartTimeout: String = "The stream took too long to start."
        internal set
    var iptvErrCantPlay: String = "Couldn't play this stream."
        internal set
    var iptvErrCatchup: String = "This recording isn't available from your provider."
        internal set
    var iptvPlayerRetryHintLive: String = "OK to retry · Up / Down for another channel · Back to exit"
        internal set
    var iptvPlayerRetryHint: String = "OK to retry · Back to exit"
        internal set
    var iptvPlayerLiveHint: String = "Up / Down to change channel · OK for the channel list · Type a number to tune"
        internal set
    var iptvPlayerPaused: String = "Paused"
        internal set
    var iptvPlayerVodHint: String = "◀ ▶ seek · ▼ audio & subtitles"
        internal set
    var iptvPlayerNextEpisode: String = "⏭ next episode"
        internal set
    var iptvPlayerAudio: String = "Audio"
        internal set
    var iptvPlayerOneAudio: String = "Only one audio track."
        internal set
    var iptvPlayerSubtitles: String = "Subtitles"
        internal set
    var iptvPlayerMono: String = "Mono"
        internal set
    var iptvPlayerStereo: String = "Stereo"
        internal set
    var iptvPlayerTrack: String = "Track %d"
        internal set

    /** Details page: the title is on the user's IPTV provider. */
    var detailsPlayOnIptv: String = "Play on IPTV"
        internal set
    var detailsResumeOnIptv: String = "Resume on IPTV"
        internal set
    var detailsEpisodesOnIptv: String = "Episodes on IPTV"
        internal set
    var profileWatchTimeSection: String = "Watch Time"
        internal set
    var profileDailyLimit: String = "Daily limit"
        internal set
    var profileBedtime: String = "Bedtime (no watching until %s)"
        internal set
    var profileWatchedToday: String = "Watched today: %s"
        internal set
    var profileResetWatchToday: String = "Reset today's time"
        internal set
    var watchMinutesShort: String = "%d min"
        internal set
    var watchHoursShort: String = "%s h"
        internal set
    var watchLimitReached: String = "Today's watch time for this profile is used up. It resets tomorrow."
        internal set
    var watchBedtimeReached: String = "It's bedtime. Watching on this profile is paused until %s."
        internal set
    var watchTimeLeftToday: String = "%s left today"
        internal set
    var settingsResumeRewindTitle: String = "Rewind when resuming"
        internal set
    var settingsSecondsShort: String = "%d s"
        internal set
    var playerEndsAt: String = "Ends at %s"
        internal set
    var librarySurpriseMe: String = "Surprise Me"
        internal set
    var librarySurpriseNothing: String = "Nothing matches these filters"
        internal set
    var profileBedtimeNow: String = "Bedtime"
        internal set
    var profileTimeUpToday: String = "Time's up today"
        internal set
    var actionShuffleSeries: String = "Shuffle All Episodes"
        internal set
    var watchTimeEndingSoon: String = "Watch time ends in %s"
        internal set
    var watchGrantMore: String = "+%d min"
        internal set
    var watchGrantHint: String = "More time needs a parent's PIN."
        internal set
    var settingsNightModeAutoTitle: String = "Night Mode at night"
        internal set
    var settingsNightModeAutoDesc: String =
        "Turns Night Mode (even volume, clearer dialogue) on by itself from %1\$s to %2\$s."
        internal set
    var sleepTimerEndOfProgramme: String = "End of programme"
        internal set
    var iptvRecentChannels: String = "Recent Channels"
        internal set
    var iptvPlayerOptions: String = "Player Options"
        internal set
    var iptvTvGuideEpg: String = "TV Guide (EPG)"
        internal set
    var iptvDisplayMode: String = "Display Mode: %s"
        internal set
    var iptvSettingsHeader: String = "IPTV Settings"
        internal set
    var iptvGroupOptions: String = "Group Options"
        internal set
    var requestsNoIssues: String = "No reported issues."
        internal set
    var profileNoParentPinWarning: String =
        "No parent profile has a PIN, so anyone can turn these limits off. " +
            "Set a PIN on a parent's profile to lock them."
        internal set
}
