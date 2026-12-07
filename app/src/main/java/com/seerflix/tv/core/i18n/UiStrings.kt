package com.seerflix.tv.core.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

@Immutable
data class UiStrings(
    val languageCode: String = "en",
    val navHome: String = "Home",
    val navShows: String = "TV Shows",
    val navMovies: String = "Movies",
    val navCollections: String = "Collections",
    val navLiveTv: String = "Live TV",
    val navNewAndPopular: String = "New & Popular",
    val navMyList: String = "My List",
    val navSearch: String = "Search",
    val navRequests: String = "Requests",
    val actionPlay: String = "Play",
    val actionResume: String = "Resume",
    val actionRequestHd: String = "Request HD",
    val actionRequest4k: String = "Request 4K",
    val actionRequestMore: String = "Request",
    val actionTrailer: String = "Trailer",
    val actionMoreInfo: String = "More Info",
    val actionMarkWatched: String = "Mark Watched",
    val actionMarkUnwatched: String = "Mark Unwatched",
    val actionExternalPlayer: String = "External Player",
    val actionReportIssue: String = "Report Issue",
    val actionCustomizeHome: String = "Customize Home",
    val actionWatchTogether: String = "Watch Together",
    val actionApprove: String = "Approve",
    val actionDecline: String = "Decline",
    val actionCancel: String = "Cancel",
    val labelExtras: String = "Extras & Specials",
    val labelVersions: String = "Versions & Editions",
    val labelChapters: String = "Chapters",
    val labelKidsLocked: String = "Requests Locked (Kids Mode)",

    // ---- Settings (0.7) ----
    val navSettings: String = "Settings",
    val settingsTitle: String = "Settings",
    val settingsPlaybackSection: String = "Playback",
    val settingsMatchCapsTitle: String = "Match this TV's capabilities",
    val settingsMatchCapsDesc: String = "The server converts anything this box, TV or receiver can't play: HDR on an SDR screen, DTS without a receiver, missing codecs. Turn off only if playback looks wrong after detection.",
    val settingsDetected: String = "Detected",
    val settingsPassthroughTitle: String = "Audio passthrough",
    val settingsPassthroughDesc: String = "Send Dolby and DTS audio untouched to a receiver or soundbar that supports it.",
    val settingsDownmixTitle: String = "Stereo downmix",
    val settingsDownmixDesc: String = "Mix surround sound down to 2.0 for TV speakers or late-night viewing.",
    val settingsFrameRateTitle: String = "Match frame rate",
    val settingsAutoSkipIntroTitle: String = "Skip intros automatically",
    val settingsAutoSkipRecapTitle: String = "Skip recaps automatically",
    val settingsAutoplayNextTitle: String = "Play next episode automatically",
    val settingsSubtitlesSection: String = "Subtitles",
    val settingsSubtitleSize: String = "Text size",
    val settingsSubtitleColor: String = "Text color",
    val settingsSubtitleBackground: String = "Background",
    val settingsSubtitleEdge: String = "Edge style",
    val settingsSubtitlePosition: String = "Position",
    val settingsSubtitlePreview: String = "This is how subtitles will look.",
    val settingsRemoteSection: String = "Remote control",
    val settingsRemoteTitle: String = "Allow control from other Jellyfin apps",
    val settingsRemoteDesc: String = "Shows this TV under \"Play on\" in Jellyfin on the web, phones and computers, and lets them pause, seek or send messages.",
    val settingsConnected: String = "Connected to server",
    val settingsConnecting: String = "Connecting...",
    val settingsDisconnected: String = "Not connected",
    val settingsDiagnosticsSection: String = "Help & diagnostics",
    val settingsSendLogsTitle: String = "Send logs to my Jellyfin server",
    val settingsSendLogsDesc: String = "Saves a report (device, playback support, recent app log, last crash) on your own server under Dashboard > Logs. Sign-in tokens are removed and nothing is sent anywhere else.",
    val settingsSendingLogs: String = "Sending...",
    val settingsLogsSent: String = "Saved on your server as %s",
    val settingsLogsDisabled: String = "Your server doesn't accept app logs. An admin can turn on \"Allow client log upload\" in Dashboard > General.",
    val settingsLogsFailed: String = "Couldn't send logs: %s",
    val settingsCrashPending: String = "Lumen closed unexpectedly last time; that report will be included.",
    val settingsServerSection: String = "Server & account",
    val settingsServerTitle: String = "Server connection",
    val settingsServerDesc: String = "Jellyfin and Seerr addresses, sign-in and Jellyfin-only mode.",
    val settingsAboutSection: String = "About",
    val settingsVersion: String = "Version %s",
    val optionOn: String = "On",
    val optionOff: String = "Off",
    val frameRateSeamless: String = "Seamless only",
    val frameRateAlways: String = "Always",
    val sizeSmall: String = "Small",
    val sizeMedium: String = "Medium",
    val sizeLarge: String = "Large",
    val sizeExtraLarge: String = "Extra large",
    val backgroundNone: String = "None",
    val backgroundLight: String = "Light",
    val backgroundMedium: String = "Medium",
    val backgroundSolid: String = "Solid",
    val colorWhite: String = "White",
    val colorYellow: String = "Yellow",
    val colorCyan: String = "Cyan",
    val colorGreen: String = "Green",
    val colorGrey: String = "Light gray",
    val edgeOutline: String = "Outline",
    val edgeDropShadow: String = "Drop shadow",
    val edgeRaised: String = "Raised",
    val edgeNone: String = "None",
    val positionBottom: String = "Bottom",
    val positionRaised: String = "Raised",
    val positionHigh: String = "High",
    val crashPromptTitle: String = "Lumen closed unexpectedly",
    val crashPromptBody: String = "Send a report to your Jellyfin server so the problem can be looked into? It stays on your server.",
    val crashPromptSend: String = "Send report",
    val crashPromptDismiss: String = "Not now",

    // ---- Library browsing (0.7) ----
    val libraryBrowseAll: String = "Browse all",
    val libraryAllMovies: String = "All Movies",
    val libraryAllShows: String = "All TV Shows",
    val librarySort: String = "Sort",
    val sortName: String = "A-Z",
    val sortDateAdded: String = "Date added",
    val sortReleased: String = "Release date",
    val sortRating: String = "Rating",
    val sortRandom: String = "Random",
    val libraryFilterAll: String = "All",
    val libraryFilterUnwatched: String = "Unwatched",
    val libraryFilterWatched: String = "Watched",
    val libraryFilterFavorites: String = "Favorites",
    val libraryAllGenres: String = "All genres",
    val libraryGenre: String = "Genre",
    val libraryTitleCount: String = "%d titles",
    val libraryEmpty: String = "Nothing matches these filters.",
    val libraryJumpHint: String = "Jump to letter",

    // ---- DVR (0.7) ----
    val dvrRecord: String = "Record",
    val dvrRecordSeries: String = "Record series",
    val dvrCancelRecording: String = "Cancel recording",
    val dvrCancelSeries: String = "Cancel series recording",
    val dvrScheduled: String = "Scheduled recordings",
    val dvrNoneScheduled: String = "No recordings scheduled",
    val dvrRecordingSet: String = "Recording scheduled",
    val dvrSeriesSet: String = "Series recording scheduled",
    val dvrCancelled: String = "Recording cancelled",
    val dvrFailed: String = "Couldn't change the recording: %s",
    val dvrRecordingBadge: String = "REC",
    val dvrWatchLive: String = "Watch live",
    val dvrProgramOptions: String = "Program options"
) {
    // The fields below are body properties, not constructor parameters: the JVM caps a
    // constructor at 255 parameters. stringsForLanguage() sets their translations in apply {}.
    // They are not part of equals()/copy(); languageCode already identifies an instance.

    // ---- Common (0.7) ----
    var commonRetry: String = "Retry"
        internal set
    var commonGoBack: String = "Go Back"
        internal set
    var commonBack: String = "Back"
        internal set
    var commonClose: String = "Close"
        internal set
    var commonRefresh: String = "Refresh"
        internal set
    var commonSave: String = "Save"
        internal set
    var commonSending: String = "Sending..."
        internal set
    var commonActive: String = "Active"
        internal set
    var commonDefault: String = "Default"
        internal set
    var commonMovie: String = "Movie"
        internal set
    var commonSeries: String = "Series"
        internal set
    var commonTvSeries: String = "TV Series"
        internal set
    var commonInLibrary: String = "In Library"
        internal set
    var commonDownloading: String = "Downloading"
        internal set
    var commonRequested: String = "Requested"
        internal set
    var commonMatchPercent: String = "%d%% Match"
        internal set
    var commonMinutesShort: String = "%dm"
        internal set
    var commonUnknownError: String = "Unknown error"
        internal set
    var commonError: String = "Error"
        internal set
    var commonNoActiveProfile: String = "No active profile selected."
        internal set
    var libraryLoadFailed: String = "Couldn't load the library"
        internal set
    var watchedUpdateFailed: String = "Couldn't update watched status: %s"
        internal set
    var myListUpdateFailed: String = "Couldn't update My List: %s"
        internal set
    var requestNeedsSeerr: String = "Connect Seerr in Server Settings to submit requests."
        internal set
    var requestsLockedKids: String = "Requests are locked in Kids Mode for this profile."
        internal set
    var requestFailed: String = "Request failed: %s"
        internal set
    var requestedTitleFeedback: String = "Requested \"%s\""
        internal set
    var requestedTitleQualityFeedback: String = "Requested \"%1\$s\" (%2\$s)"
        internal set
    var requestedMissingOne: String = "Requested 1 missing title"
        internal set
    var requestedMissingMany: String = "Requested %d missing titles"
        internal set
    var requestedMissingInOne: String = "Requested 1 missing title in %s"
        internal set
    var requestedMissingInMany: String = "Requested %1\$d missing titles in %2\$s"
        internal set
    var requestsSubmitFailed: String = "Unable to submit requests"
        internal set

    // ---- Details screen (0.7) ----
    var detailsTitleNotFound: String = "Title not found"
        internal set
    var detailsSeasonsEpisodes: String = "Seasons & Episodes"
        internal set
    var detailsPartOf: String = "Part of %s"
        internal set
    var detailsRequestMissing: String = "Request Missing (%d)"
        internal set
    var detailsMoreLikeThis: String = "More Like This"
        internal set
    var detailsTrailersMore: String = "Trailers & More"
        internal set
    var detailsCast: String = "Cast"
        internal set
    var detailsPlayTrailer: String = "Play Trailer"
        internal set
    var detailsPlayExtra: String = "Play Extra"
        internal set
    var detailsRequest4kMore: String = "Request 4K / More"
        internal set
    var detailsRequestHd4k: String = "Request to Watch"
        internal set
    var detailsInMyList: String = "In My List"
        internal set
    var detailsReminderSet: String = "Reminder Set"
        internal set
    var detailsRemindMe: String = "Remind Me"
        internal set
    var detailsRemoveProgress: String = "Remove Progress"
        internal set
    var detailsCancelRequest: String = "Cancel Request"
        internal set
    var detailsTierAvailable: String = "%s Available"
        internal set
    var detailsTierPartial: String = "%s Partial"
        internal set
    var detailsTierDownloading: String = "%s Downloading"
        internal set
    var detailsTierRequested: String = "%s Requested"
        internal set
    var detailsTierNotInLibrary: String = "%s Not Available"
        internal set
    var detailsNotOnServer: String = "Not Available Yet"
        internal set
    var detailsRequestTitle: String = "Request \"%s\""
        internal set
    var detailsRequestIntro: String = "We'll add this to your library automatically as soon as it's ready."
        internal set
    var detailsQualityHd: String = "Standard (HD)"
        internal set
    var detailsQuality4k: String = "Ultra HD (4K)"
        internal set
    var detailsAlreadyInLibrary: String = "Already ready to watch"
        internal set
    var detailsAlreadyRequested: String = "Already requested"
        internal set
    var detailsStandardProfile: String = "Fast download, works on every TV"
        internal set
    var details4kProfile: String = "Best picture quality for 4K TVs"
        internal set
    var detailsLoadingProfiles: String = "Loading advanced options..."
        internal set
    var detailsSelectSeasons: String = "Select Seasons (%d selected):"
        internal set
    var detailsSendRequest: String = "Send Request"
        internal set
    var detailsServer: String = "Server"
        internal set
    var detailsQualityProfile: String = "Quality Profile"
        internal set
    var detailsRootFolder: String = "Root Folder"
        internal set
    var detailsIssueHint: String = "Describe the playback or subtitle issue (optional)"
        internal set
    var detailsReporting: String = "Reporting..."
        internal set
    var detailsSubmitIssue: String = "Submit Issue"
        internal set
    var detailsLoadFailed: String = "Failed to load details"
        internal set
    var detailsBlockedForProfile: String = "This title isn't available on this profile."
        internal set
    var detailsRequestSent: String = "Request sent! We'll add it as soon as it's ready."
        internal set
    var detailsRequestCancelled: String = "Request cancelled"
        internal set
    var detailsCancelFailed: String = "Cancel failed: %s"
        internal set
    var detailsIssueNeedsSeerr: String = "Issue reporting isn't set up on this server."
        internal set
    var detailsIssueReported: String = "Thanks! Issue reported."
        internal set
    var detailsIssueFailed: String = "Failed to report issue: %s"
        internal set
    var detailsMarkedWatched: String = "Marked as watched"
        internal set
    var detailsMarkedUnwatched: String = "Marked as unwatched"
        internal set
    var detailsOpeningExternalPlayer: String = "Opening external player..."
        internal set
    var detailsNoExternalPlayer: String = "No compatible external video player installed"
        internal set
    var detailsExternalPlayerFailed: String = "External player failed: %s"
        internal set
    var detailsAddedToMyList: String = "Added to My List"
        internal set
    var detailsRemovedFromMyList: String = "Removed from My List"
        internal set
    var detailsReminderAdded: String = "Reminder set for release"
        internal set
    var detailsReminderRemoved: String = "Reminder removed"
        internal set
    var detailsRemovedFromContinue: String = "Removed from Continue Watching"
        internal set
    var issueVideo: String = "Video Problem"
        internal set
    var issueAudio: String = "Audio Sync / Missing"
        internal set
    var issueSubtitle: String = "Subtitles"
        internal set
    var issueOther: String = "Other"
        internal set

    // ---- Home screen (0.7) ----
    var homeProfileFallback: String = "Profile"
        internal set
    var homeLoadingHub: String = "Loading your library…"
        internal set
    var homeMyListEmpty: String = "Your My List is empty"
        internal set
    var homeMyListEmptyHint: String = "Save movies and shows to My List so you can find them here anytime."
        internal set
    var homeNoTitlesMatch: String = "No titles match \"%s\""
        internal set
    var homeNoTitlesMatchHint: String = "Switch back to All or pick another category to keep browsing."
        internal set
    var homeNothingYet: String = "Nothing to show here yet"
        internal set
    var homeNothingYetHint: String = "No titles were found yet. Try Refresh in your profile menu."
        internal set
    var homeAppearance: String = "Appearance"
        internal set
    var homeUpdate: String = "Update"
        internal set
    var homeAppUpdate: String = "App Update"
        internal set
    var homeServers: String = "Servers"
        internal set
    var homeFilterWatchNow: String = "Watch Now"
        internal set
    var homeFilterRequestable: String = "Available to Request"
        internal set
    var homeJellyfinOnlyMode: String = "Jellyfin-Only Mode"
        internal set
    var homeKidsModeActive: String = "Kids Mode Active"
        internal set
    var homeSyncPlayChip: String = "Watch Party: %s"
        internal set
    var homeRequestedDownloading: String = "Requested / Downloading"
        internal set
    var homeAvailableToRequest: String = "Available to Request"
        internal set
    var homeRemoveFromMyList: String = "Remove from My List"
        internal set
    var homeAddToMyList: String = "Add to My List"
        internal set
    var homeDetailsCastTrailers: String = "Details, Cast & Trailers"
        internal set
    var homeRemoveFromContinue: String = "Remove from Continue Watching"
        internal set
    var homeNoCollections: String = "No collections yet"
        internal set
    var homeNoCollectionsHint: String = "Movie collections and sagas from your library will appear here."
        internal set
    var homeCollectionsSubtitle: String = "Browse movie sagas and see if any sequels are missing."
        internal set
    var homeCollectionEmpty: String = "No titles found in this collection."
        internal set
    var homeMissingFromLibrary: String = "Not in Library Yet"
        internal set
    var homeDetails: String = "Details"
        internal set
    var homeJustArrived: String = "Just Arrived • %s"
        internal set
    var homeJustArrivedBody: String = "Your requested title is ready to watch."
        internal set
    var homeDismiss: String = "Dismiss"
        internal set
    var homeLoadFailed: String = "Failed to load catalog"
        internal set
    var homePresetSwitched: String = "Switched UI preset to %s"
        internal set
    var homeLayoutSaved: String = "Saved Home layout customization"
        internal set
    var homeMarkedWatched: String = "Marked \"%s\" as Watched"
        internal set
    var homeMarkedUnwatched: String = "Marked \"%s\" as Unwatched"
        internal set
    var homeAddedToMyList: String = "Added \"%s\" to My List"
        internal set
    var homeRemovedFromMyList: String = "Removed \"%s\" from My List"
        internal set
    var homeContinueRemoveFailed: String = "Couldn't remove from Continue Watching: %s"
        internal set
    var genreAll: String = "All Genres"
        internal set
    var genreAction: String = "Action & Adventure"
        internal set
    var genreComedy: String = "Comedies"
        internal set
    var genreSciFi: String = "Sci-Fi & Fantasy"
        internal set
    var genreHorrorMystery: String = "Horror & Mystery"
        internal set
    var genreDrama: String = "Dramas"
        internal set
    var genreCrime: String = "Crime"
        internal set
    var genreThriller: String = "Thrillers"
        internal set
    var genreDocumentary: String = "Documentaries"
        internal set
    var genreAnimation: String = "Animation"
        internal set
    var genreFamily: String = "Family"
        internal set
    var genreFantasy: String = "Fantasy"
        internal set
    var genreRomance: String = "Romance"
        internal set
    var genreReality: String = "Reality TV"
        internal set
    var genreKids: String = "Kids"
        internal set
    var genreHistory: String = "History & War"
        internal set
    var genreMusic: String = "Music"
        internal set
    var actionPlayMovie: String = "Play Movie"
        internal set
    var actionPlayShow: String = "Play Show"
        internal set
    var homeCategories: String = "Categories"
        internal set
    var homeCategoriesTitle: String = "Browse Categories"
        internal set
    var homeContinueWatchingFor: String = "Continue Watching for %s"
        internal set
    var badgeRecentlyAdded: String = "Recently Added"
        internal set
    var badgeNewSeason: String = "New Season"
        internal set
    var badgeNewEpisode: String = "New Episode"
        internal set
    var upcomingTonight: String = "Tonight"
        internal set
    var upcomingToday: String = "Today"
        internal set
    var upcomingTomorrow: String = "Tomorrow"
        internal set
    var upcomingInDays: String = "In %d days"
        internal set
    /** java.time pattern for a short month + day release date (no year). */
    var upcomingDatePattern: String = "MMM d"
        internal set
    var upcomingNowInLibrary: String = "Now in Library"
        internal set
    var upcomingDigital: String = "Digital"
        internal set
    var upcomingDisc: String = "DVD / Blu-ray"
        internal set
    var collectionOwnedOfTotal: String = "%1\$d of %2\$d in Library"
        internal set
    var collectionOwnedCount: String = "%d in Library"
        internal set

    // ---- Live TV guide (0.7) ----
    var liveNoChannels: String = "No Live TV Channels Found"
        internal set
    var liveNoChannelsHint: String = "Configure an IPTV / HDHomeRun tuner & XMLTV guide in Jellyfin Dashboard → Live TV."
        internal set
    var liveGuideTitle: String = "Live TV & DVR Guide"
        internal set
    var liveChannelCount: String = "Channels: %d • Select any channel to tune in live."
        internal set
    var liveStream: String = "Live Stream"
        internal set
    var liveOnNow: String = "ON NOW • %s"
        internal set
    var liveUpNext: String = "UP NEXT"
        internal set
    var liveTuneIn: String = "Tune In"
        internal set
    var liveDvrRecordings: String = "DVR Recordings"
        internal set

    // ---- Customize Home dialog (0.7) ----
    var customizeTitle: String = "Customize Home Layout • %s"
        internal set
    var customizePinLibraries: String = "Pin Jellyfin Libraries as Home Rows"
        internal set
    var customizeStartupTab: String = "Default Startup Tab"
        internal set
    var customizeHideReorder: String = "Hide / Reorder Home Rows"
        internal set
    var customizeShow: String = "Show"
        internal set
    var customizeHide: String = "Hide"
        internal set
    var customizeUp: String = "Up"
        internal set
    var customizeDown: String = "Down"
        internal set
    var customizeSave: String = "Save Layout"
        internal set

    // ---- SyncPlay dialog (0.7) ----
    var syncPlayTitle: String = "Watch Together"
        internal set
    var syncPlayDefaultRoom: String = "Movie Night"
        internal set
    var syncPlayActiveRoom: String = "Active Room: %s"
        internal set
    var syncPlayViewers: String = "Viewers: %1\$d • %2\$s"
        internal set
    var syncPlayLeave: String = "Leave Room"
        internal set
    var syncPlayNewName: String = "New Watch Party Name"
        internal set
    var syncPlayCreate: String = "Create Watch Party"
        internal set
    var syncPlayRooms: String = "Active Watch Parties"
        internal set
    var syncPlayNoRooms: String = "No active watch parties yet. Create one above and start playing!"
        internal set
    var syncPlayParticipants: String = "Participants: %1\$d • %2\$s"
        internal set
    var syncPlayJoin: String = "Join"
        internal set
    var syncPlayStarted: String = "Started watch party: %s"
        internal set
    var syncPlayUnavailable: String = "Watch Together unavailable: %s"
        internal set
    var syncPlayCheckJellyfin: String = "Check your connection"
        internal set
    var syncPlayJoined: String = "Joined watch party: %s"
        internal set
    var syncPlayRoomFallback: String = "Room"
        internal set
    var syncPlayJoinFailed: String = "Couldn't join watch party: %s"
        internal set
    var syncPlayLeft: String = "Left the watch party"
        internal set
    var syncPlayLeaveFailed: String = "Couldn't leave watch party: %s"
        internal set
    var syncPlayGroupFallback: String = "Watch Party"
        internal set
    var syncPlayNoticeLeft: String = "Left the watch party"
        internal set
    var syncPlayNoticeAccessDenied: String = "Someone in the group can't access this title"
        internal set
    var syncPlayNoticeUserJoined: String = "%s joined the watch party"
        internal set
    var syncPlayNoticeUserLeft: String = "%s left the watch party"
        internal set
    var syncPlayNoticeWaiting: String = "Waiting for everyone to be ready..."
        internal set
    var syncPlayStatePlaying: String = "Playing"
        internal set
    var syncPlayStatePaused: String = "Paused"
        internal set
    var syncPlayStateIdle: String = "Idle"
        internal set
    var syncPlayStateWaiting: String = "Waiting"
        internal set

    // ---- App update dialog (0.7) ----
    var updateAvailable: String = "Lumen %s Available"
        internal set
    var updateReleaseLink: String = "GitHub Release: %s"
        internal set
    var updateDownloadAndInstall: String = "Download & Install"
        internal set
    var updateInstallNow: String = "Install Update"
        internal set
    var updateAllowPermission: String = "Allow & Install"
        internal set
    var updateRetry: String = "Retry Download"
        internal set
    var updateDownloading: String = "Downloading update…"
        internal set
    var updateDownloadingPercent: String = "Downloading update… %1\$d%% (%2\$s / %3\$s)"
        internal set
    var updatePermissionHint: String = "Enable \"Install unknown apps\" for Lumen in TV settings, then return here to install."
        internal set
    var updateReadyHint: String = "Update downloaded. Press Install Update if the Android installer didn't open."
        internal set
    var updateFailedPrefix: String = "Update failed: %s"
        internal set
    var updateDownloadFailed: String = "Download failed"
        internal set
    var updateInstallerUnavailable: String = "Could not open Android package installer."
        internal set
    var updateAutoToggleLabel: String = "Auto-update when Lumen opens"
        internal set
    var updateAutoToggleDesc: String = "Automatically download new versions on startup and prompt to install"
        internal set
    var updateLater: String = "Later"
        internal set
    var settingsUpdatesSection: String = "App Updates"
        internal set
    var settingsAutoUpdateTitle: String = "Auto-Update App"
        internal set
    var settingsAutoUpdateDesc: String = "Automatically download new versions when Lumen opens and prompt you to install"
        internal set
    var settingsCheckUpdatesTitle: String = "Check for Updates"
        internal set
    var settingsCheckUpdatesDesc: String = "Current version: %s · Press OK to check now"
        internal set
    var settingsCheckingUpdates: String = "Checking for updates…"
        internal set
    var settingsUpdateUpToDate: String = "You're on the latest version (%s)"
        internal set
    var settingsUpdateFound: String = "Lumen %s is available · Press OK to update"
        internal set
    var settingsUpdateCheckFailed: String = "Couldn't check for updates right now"
        internal set

    // ---- Player (0.7) ----
    var playerSubtitleSyncHud: String = "Subtitle Sync: %s"
        internal set
    var playerSkippedRecapUndo: String = "Skipped Recap • Undo"
        internal set
    var playerSkippedIntroUndo: String = "Skipped Intro • Undo"
        internal set
    var playerSkipRecap: String = "Skip Recap"
        internal set
    var playerSkipIntro: String = "Skip Intro"
        internal set
    var playerNextEpisode: String = "Next Episode"
        internal set
    var playerPause: String = "Pause"
        internal set
    var playerBack10: String = "Back 10s"
        internal set
    var playerForward10: String = "Forward 10s"
        internal set
    var playerEpisodes: String = "Episodes"
        internal set
    var playerAudioSubtitles: String = "Audio & Subtitles"
        internal set
    var playerCaptions: String = "Captions"
        internal set
    var playerAudio: String = "Audio"
        internal set
    var playerChapters: String = "Chapters"
        internal set
    var playerCaptionStyle: String = "Caption Style"
        internal set
    var playerNoSubtitles: String = "No subtitle tracks in this stream"
        internal set
    var playerNoAudioTracks: String = "Default audio track"
        internal set
    var playerPlaybackSettings: String = "Playback Settings"
        internal set
    var playerVideoStream: String = "Video Stream"
        internal set
    var playerAudioInfo: String = "Audio: %s"
        internal set
    var playerQualityInfo: String = "Quality: %1\$s • %2\$s"
        internal set
    var playerNextIn: String = "Next Episode in %ds"
        internal set
    var playerUpNext: String = "Up Next"
        internal set
    var playerPlayNow: String = "Play Now"
        internal set
    var playerWatchCredits: String = "Watch Credits"
        internal set
    var playerLive: String = "LIVE"
        internal set
    var playerSeekPreview: String = "Seek preview"
        internal set
    var playerSelectEpisode: String = "Select an episode to play"
        internal set
    var playerNotOnJellyfin: String = "Not available yet"
        internal set
    var playerNowPlaying: String = "Now Playing"
        internal set
    var playerChaptersCount: String = "Chapters (%d)"
        internal set
    var playerAudioTracks: String = "Audio Tracks"
        internal set
    var playerAudioTrackN: String = "Audio %d"
        internal set
    var playerSubtitleTrackN: String = "Subtitle %d"
        internal set
    /** %s = the subtitle provider's id for a search result without a name. */
    var playerRemoteSubtitleFallback: String = "Subtitle %s"
        internal set
    var playerChapterN: String = "Chapter %d"
        internal set
    var playerTrailerResolveFailed: String = "Unable to play trailer right now"
        internal set
    var playerInvalidItem: String = "This title couldn't be opened"
        internal set
    var playerNoProfile: String = "Please select a profile first"
        internal set
    var playerInitFailed: String = "Couldn't start playback"
        internal set
    /** %s = the quality the player fell back to. */
    var playerTranscodeFallback: String = "Adjusted video format for this TV (%s)"
        internal set
    var playerStreamError: String = "Couldn't play this video"
        internal set
    var playerPlaybackError: String = "Playback error: %s"
        internal set
    var playerErrorSignInAgain: String = "Sign in again to the server this title is on to play it"
        internal set
    var playerErrorNoEpisodes: String = "No playable episodes found for %s"
        internal set
    var playerErrorNoSources: String = "This title isn't ready to play right now"
        internal set
    var playerErrorNotSignedIn: String = "Not signed in to that server"
        internal set
    /** %s = language code searched. */
    var playerNoRemoteSubtitles: String = "No remote subtitles found for %s"
        internal set
    var playerSubtitleSearchFailed: String = "Subtitle search failed: %s"
        internal set
    var playerSubtitleDownloaded: String = "Subtitle downloaded — reloading track…"
        internal set
    var playerSubtitleDownloadFailed: String = "Download failed: %s"
        internal set
    var playerSubtitleDownloads: String = "%d downloads"
        internal set
    /** Channel number, channel name. */
    var playerChannelBanner: String = "CH %1\$s · %2\$s"
        internal set
    var playerOpenWithExternal: String = "Open with External Player"
        internal set
    var playerAssEngine: String = "ASS / SSA Subtitle Engine"
        internal set
    var playerAssTrackN: String = "ASS Track #%s"
        internal set
    var playerSubtitleSync: String = "Subtitle Sync (%s)"
        internal set
    var playerSubtitleSyncBitmap: String = "Text subtitles only — bitmap tracks (PGS/VobSub) cannot be shifted."
        internal set
    var playerSearchSubtitles: String = "Search / Download Subtitles"
        internal set
    var playerSearching: String = "Searching…"
        internal set
    var playerSpeed: String = "Playback Speed"
        internal set
    var playerVideoQuality: String = "Video Quality"
        internal set
    var playerAudioRouting: String = "Home Theater & Audio Routing"
        internal set
    var playerPassthrough: String = "Audio Passthrough (HDMI / Atmos / DTS)"
        internal set
    var playerDownmix: String = "Stereo 2.0 Downmix (Night / Soundbar)"
        internal set
    var playerAutomation: String = "Automation & Display"
        internal set
    var playerSubtitleSize: String = "Subtitle Size"
        internal set
    var playerSubtitleBackground: String = "Subtitle Background"
        internal set
    var playerStreamInfo: String = "Stream Info Overlay"
        internal set
    var qualityAuto: String = "Auto (Direct Play)"
        internal set
    var assStyled: String = "Styled (ASS)"
        internal set
    var assBurnIn: String = "Server Burn-In"
        internal set
    var assPlain: String = "Plain Text"
        internal set

    // ---- Profiles (0.7) ----
    var profileDone: String = "Done"
        internal set
    var profileManage: String = "Manage Profiles"
        internal set
    var profileWhoIsWatching: String = "Who's watching?"
        internal set
    var profileSignInPassword: String = "Sign In with Password"
        internal set
    var profileQuickConnect: String = "Quick Connect"
        internal set
    var profileQuickConnectHint: String = "Open Jellyfin or Seerr on your phone/computer → Quick Connect, and enter this code:"
        internal set
    var profileWaitingApproval: String = "Waiting for approval…"
        internal set
    var profileDetectedAccounts: String = "Detected Jellyfin Accounts:"
        internal set
    var profileUsername: String = "Jellyfin Username"
        internal set
    var profilePassword: String = "Password"
        internal set
    var profileSigningIn: String = "Signing in..."
        internal set
    var profileSignIn: String = "Sign In"
        internal set
    var profileUseQuickConnect: String = "Use Quick Connect"
        internal set
    var profileUsePassword: String = "Use Password"
        internal set
    var profileEnterPin: String = "Enter PIN for %s"
        internal set
    var profileSettingsTitle: String = "Profile Settings • %s"
        internal set
    var profileTabAppearance: String = "Appearance & Language"
        internal set
    var profileTabTheater: String = "Home Theater"
        internal set
    var profileTabKids: String = "Kids & PIN"
        internal set
    var profileUiPreset: String = "UI Preset"
        internal set
    var profileAppLanguage: String = "App UI Language"
        internal set
    var profileMetadataLanguage: String = "Metadata / Seerr Language"
        internal set
    var profileAutoplayPreviews: String = "Autoplay Previews While Browsing"
        internal set
    var profilePassthrough: String = "HDMI Audio Passthrough (TrueHD / DTS-HD / EAC3)"
        internal set
    var profileDownmix: String = "Stereo Downmix (TV Speakers / Night Mode)"
        internal set
    var profileAssSubtitles: String = "ASS / SSA Anime Subtitles"
        internal set
    var profilePreferredLanguage: String = "Preferred Audio / Subtitle Language"
        internal set
    var profileAudioChip: String = "Aud: %s"
        internal set
    var profileSubtitleChip: String = "Sub: %s"
        internal set
    var profileKidsMode: String = "Kids Profile Mode (Parental Filter)"
        internal set
    var profileAllowKidsRequests: String = "Allow Seerr Requests in Kids Mode"
        internal set
    var profileMaxRating: String = "Max Allowed Content Rating"
        internal set
    var ratingAll: String = "All Ages (Unrestricted)"
        internal set
    var ratingTeen: String = "Teen (PG-13 / TV-14)"
        internal set
    var ratingFamily: String = "Family (PG / TV-PG)"
        internal set
    var ratingKids: String = "Kids Only (G / TV-Y)"
        internal set
    var profilePinLocked: String = "Profile PIN (Currently Locked)"
        internal set
    var profileSetPin: String = "Set 4-Digit Profile PIN"
        internal set
    var profilePinNewPlaceholder: String = "•••• (enter new 4 digits)"
        internal set
    var profilePinPlaceholder: String = "4 digits (optional)"
        internal set
    var profileRemovePin: String = "Remove PIN"
        internal set
    var profilePinInvalid: String = "PIN must be exactly 4 digits."
        internal set
    var profileConfirmDelete: String = "Confirm Delete"
        internal set
    var profileDelete: String = "Delete Profile"
        internal set
    var profileEdit: String = "Edit Profile"
        internal set
    var profilePinProtected: String = "PIN Protected"
        internal set
    var profileAdd: String = "Add Profile"
        internal set
    var profilePinIncorrect: String = "Incorrect PIN. Try again."
        internal set
    var profilePinLockedOut: String = "Too many incorrect attempts. Try again in %ds."
        internal set
    var profileInvalidCredentials: String = "Invalid Jellyfin username or password."
        internal set
    var profileSignInForbidden: String = "Sign-in forbidden (HTTP 403). Check account permissions."
        internal set
    var profileSignInFailed: String = "Sign-in failed"
        internal set
    var profileQuickConnectDisabled: String = "Quick Connect is not enabled on this server — sign in with your password below."
        internal set
    var profileQuickConnectExpired: String = "Quick Connect code expired or the server stopped responding — sign in with your password, or switch back to Quick Connect for a new code."
        internal set

    // ---- UI presets (0.7) ----
    var presetPickerTitle: String = "Appearance & UI Preset"
        internal set
    var presetPickerSubtitle: String = "Personalize the layout and look for %s"
        internal set
    var presetNetflixDesc: String = "Top tab bar • Tall billboard • Top 10 numerals • Crimson accent"
        internal set
    var presetAppleTvDesc: String = "Floating glass bar • Tall full-bleed hero • 16:9 widescreen cards"
        internal set
    var presetDisneyDesc: String = "Top header bar • Midnight navy canvas • Electric blue glow"
        internal set

    // ---- Requests screen (0.7) ----
    var requestsTitle: String = "Requests & Downloads"
        internal set
    var requestsSubtitle: String = "Track requested movies & shows • Updates automatically"
        internal set
    var requestsSubtitleJellyfinOnly: String = "Requests aren't set up yet • Connect a request server in Settings"
        internal set
    var requestsSeerrNotConnected: String = "Requests Aren't Set Up Yet"
        internal set
    var requestsSeerrNotConnectedHint: String = "Ask your server admin to connect Seerr in Server Settings to request new movies and shows."
        internal set
    var requestsEmpty: String = "No requests yet — search for any movie or show to request it."
        internal set
    var requestsRequestedBy: String = "Requested by %1\$s • %2\$s"
        internal set
    var requestsFilterAvailable: String = "Ready"
        internal set
    var requestsLoadFailed: String = "Couldn't load requests"
        internal set
    var requestsApproved: String = "Approved \"%s\""
        internal set
    var requestsDeclined: String = "Declined \"%s\""
        internal set
    var requestsApproveFailed: String = "Couldn't approve request"
        internal set
    var requestsDeclineFailed: String = "Couldn't decline request"
        internal set

    // ---- Search screen (0.7) ----
    var searchVoicePrompt: String = "Search movies, TV shows, or actors"
        internal set
    var searchPlaceholderSeerr: String = "Search movies, TV shows, or actors..."
        internal set
    var searchPlaceholderLibrary: String = "Search movies, TV shows, or actors..."
        internal set
    var searchVoice: String = "Voice Search"
        internal set
    var searchFilmography: String = "Filmography • %s"
        internal set
    var searchGenreHeader: String = "Genre • %s"
        internal set
    var searchClear: String = "Clear"
        internal set
    var searchTopSearches: String = "Top Searches"
        internal set
    var searchTypeHint: String = "Type a movie, TV show, or actor name to search."
        internal set
    var searchNoMatches: String = "No matching titles found."
        internal set
    var searchNoResults: String = "No results found for \"%s\""
        internal set
    var searchPeople: String = "People"
        internal set
    var searchFilmographyFallback: String = "Filmography"
        internal set

    // ---- Setup screen (0.7) ----
    var setupTitle: String = "TV Server Setup"
        internal set
    var setupUpdateReady: String = "Update %s Ready"
        internal set
    var setupIntro: String = "Add your Jellyfin server (and optional Seerr v3+ request server). Local LAN URLs auto-failover to remote URLs when away from home."
        internal set
    var setupJellyfinUrl: String = "Jellyfin Server URL (Primary / Remote)"
        internal set
    var setupJellyfinUrlPlaceholder: String = "https://jellyfin.example.com or http://192.168.1.100:8096"
        internal set
    var setupJellyfinLocalUrl: String = "Jellyfin Local LAN URL (Optional Dual Failover)"
        internal set
    var setupJellyfinOnlyDesc: String = "Skip Seerr/Jellyseerr and browse your Jellyfin library directly"
        internal set
    var setupSeerrUrl: String = "Seerr v3+ / Jellyseerr URL (Primary / Remote)"
        internal set
    var setupSeerrLocalUrl: String = "Seerr Local LAN URL (Optional Dual Failover)"
        internal set
    var setupSeerrApiKey: String = "Seerr API Key (Optional — from Seerr Settings)"
        internal set
    var setupSeerrApiKeyPlaceholder: String = "Leave blank to sign in automatically with your Jellyfin account"
        internal set
    var setupSelfSigned: String = "Trust Self-Signed HTTPS Certificates"
        internal set
    var setupSelfSignedDesc: String = "Useful for homelab reverse proxies using local CA certs"
        internal set
    var setupConnect: String = "Connect & Continue"
        internal set
    var setupDiscovery: String = "LAN Auto-Discovery"
        internal set
    var setupDiscoveryScanning: String = "Broadcasting Jellyfin discovery on UDP 7359…"
        internal set
    var setupDiscoveryNone: String = "No servers auto-discovered yet. Press Scan to search your LAN."
        internal set
    var setupCompanion: String = "Phone Companion Setup"
        internal set
    var setupCompanionHint: String = "Hate typing URLs with a TV remote? Scan with your phone on the same Wi-Fi to paste URLs directly:"
        internal set
    var setupCompanionQr: String = "Setup Companion QR Code"
        internal set
    var setupCompanionOffline: String = "Connect TV to Wi-Fi / Ethernet to start mobile companion web setup."
        internal set
    var setupScanNetwork: String = "Scan Network"
        internal set
    var setupScanning: String = "Scanning…"
        internal set
    var setupScan: String = "Scan"
        internal set
    var setupCompanionReceived: String = "Received settings from phone companion! Ready to connect."
        internal set
    var setupJellyfinOnlyEnabled: String = "Jellyfin-Only Mode enabled (Seerr requests optional)"
        internal set
    var setupFoundServers: String = "Jellyfin servers found on your network: %d"
        internal set
    var setupSelectedServer: String = "Selected %1\$s (%2\$s)"
        internal set
    var setupNeedJellyfinUrl: String = "Please enter a Jellyfin URL or pick a discovered server."
        internal set
    var setupNeedSeerrUrl: String = "Please enter a Seerr URL, or enable Jellyfin-Only Mode."
        internal set
    var setupTesting: String = "Testing server connections..."
        internal set
    var setupConnected: String = "Connected to %1\$s (%2\$s)"
        internal set
    var setupConnectionFailed: String = "Connection failed: %s"
        internal set
    var setupCheckUrls: String = "Check URLs and network"
        internal set

    // ---- Hero banner & cards (0.7) ----
    var heroFilm: String = "FILM"
        internal set
    /** Netflix banner ranking line, e.g. "#2 in Movies Today". */
    var heroTop10RankMovies: String = "#%d in Movies Today"
        internal set
    var heroTop10RankShows: String = "#%d in TV Shows Today"
        internal set
    var heroSeries: String = "SERIES"
        internal set
    var heroFeaturedFilm: String = "FEATURED FILM"
        internal set
    var heroFeaturedSeries: String = "FEATURED SERIES"
        internal set
    var heroViewProgress: String = "View Progress"
        internal set
    var heroTogglePreviewAudio: String = "Toggle preview audio"
        internal set
    var cardDownloading: String = "Downloading..."
        internal set
    var cardPartial: String = "Partial"
        internal set
    var cardBadgePlay: String = "PLAY"
        internal set
    var cardBadgeRequest: String = "+ Request"
        internal set
    var cardCollection: String = "COLLECTION"
        internal set
    var cardTopRank: String = "TOP %d"
        internal set
    var cardHoldOk: String = "Hold OK"
        internal set
    var profileMenuSwitchProfile: String = "Switch Profile"
        internal set
    var homeFilterAllTitles: String = "All titles"
        internal set
    var cardTimeLeft: String = "%s left"
        internal set
    var librarySortFilter: String = "Sort & Filter"
        internal set
    var librarySortBy: String = "Sort by"
        internal set
    var libraryShow: String = "Show"
        internal set
    var detailsMore: String = "More"
        internal set
    var detailsTabEpisodes: String = "Episodes"
        internal set
    var detailsTabCollection: String = "Collection"
        internal set
    var profileParentPinName: String = "a parent profile"
        internal set

    // ---- Several Jellyfin servers ----
    var serversSection: String = "Other servers"
        internal set
    var serversAddTitle: String = "Add another server"
        internal set
    var serversAddDesc: String = "Merge a friend's Jellyfin library into Home, search and your libraries. Requests, Live TV and Watch Together stay on your own server."
        internal set
    var serverStatusOnline: String = "Signed in as %s"
        internal set
    var serverStatusOffline: String = "Can't reach this server right now. Its titles are hidden until it is back."
        internal set
    var serverStatusAuth: String = "This server signed you out. Select to sign in again."
        internal set
    var serverStatusNotSignedIn: String = "This profile isn't signed in here. Select to sign in."
        internal set
    var serverBitrateTitle: String = "Streaming quality limit for %s"
        internal set
    var serverBitrateNoLimit: String = "No limit"
        internal set
    var serverRemove: String = "Remove %s"
        internal set
    var serverRemoveDesc: String = "Its titles disappear from this TV for every profile. Nothing on the server is deleted."
        internal set
    var serverRemoveConfirm: String = "Select again to remove %s"
        internal set
    var serverSignIn: String = "Sign in"
        internal set
    var serverSignInAgain: String = "Sign in again"
        internal set
    var serverReSignInTitle: String = "Sign in again to %s"
        internal set
    var serverReSignInBody: String = "This server no longer accepts the saved sign-in (the password may have changed). Its titles are hidden until you sign in again. Everything else keeps working."
        internal set
    var serverReSignInLater: String = "Later"
        internal set
    var addServerIntro: String = "Enter the address of the other Jellyfin server. If it is on this network, pick it from the list. You sign in on the next step."
        internal set
    var addServerAddress: String = "Server address"
        internal set
    var addServerLocalAddress: String = "Address on this network (optional)"
        internal set
    var addServerTrustSelfSigned: String = "Trust this server's self-signed certificate"
        internal set
    var addServerContinue: String = "Continue"
        internal set
    var addServerChecking: String = "Checking..."
        internal set
    var addServerPhoneHint: String = "Or type the address on your phone: scan the code while on the same Wi-Fi."
        internal set
    var addServerSignInTitle: String = "Sign in to %s"
        internal set
    var addServerSignInHint: String = "Your username from this profile is filled in. Enter the password for your account on this server. Only the sign-in token is kept, never the password."
        internal set
    var addServerUsername: String = "Username"
        internal set
    var addServerPassword: String = "Password"
        internal set
    var addServerSigningIn: String = "Signing in..."
        internal set
    var addServerUseQuickConnect: String = "Use Quick Connect"
        internal set
    var addServerUsePassword: String = "Use a password instead"
        internal set
    var addServerQuickConnectHint: String = "On a device where you are already signed in to %s, open Quick Connect and enter this code:"
        internal set
    var addServerQuickConnectWaiting: String = "Waiting for approval..."
        internal set
    var addServerSyncing: String = "Signed in. Adding the library of %s..."
        internal set
    var addServerErrorUsername: String = "Enter a username."
        internal set
    var addServerErrorCredentials: String = "Couldn't sign in as %s. Check the password, try a different username, or use Quick Connect."
        internal set
    var addServerErrorQuickConnect: String = "Quick Connect isn't available on this server. Sign in with a password instead."
        internal set
    var addServerErrorQuickConnectExpired: String = "The Quick Connect code wasn't approved in time. Try again or use a password."
        internal set
    var homeServerOffline: String = "%s is offline. Showing everything else."
        internal set
    var homeServerNeedsSignIn: String = "%s needs a new sign-in (Settings > Other servers)."
        internal set
    var homeNothingForProfileHint: String = "Nothing here is rated for this profile. Titles without a rating are hidden on Kids and rating-limited profiles."
        internal set

    // ---- Phase 1: Playback, Track Parity & Diagnostics (0.9.3) ----
    var playerBurnInBadge: String = "Burn-in"
        internal set
    var playerForcedBadge: String = "Forced"
        internal set
    var playerBitmapBurnInSection: String = "Image Subtitles (Server Burn-In)"
        internal set
    var playerAudioSync: String = "Audio Sync (%s)"
        internal set
    var playerAudioSyncHud: String = "Audio Sync: %s"
        internal set
    var playerAudioSyncHint: String = "Applies to decoded PCM audio (bypassed in HDMI passthrough)."
        internal set
    var playerAspectRatio: String = "Aspect Ratio / Zoom"
        internal set
    var resizeModeFit: String = "Fit"
        internal set
    var resizeModeFill: String = "Fill / Crop"
        internal set
    var resizeModeStretch: String = "Stretch"
        internal set
    var playerSleepTimer: String = "Sleep Timer"
        internal set
    var sleepTimerEndOfVideo: String = "End of video"
        internal set
    var sleepTimerHudSet: String = "Sleep timer set: %s"
        internal set
    var sleepTimerHudCancelled: String = "Sleep timer cancelled"
        internal set
    var sleepTimerHudTriggered: String = "Sleep timer reached — playback paused"
        internal set
    var sleepTimerMinutesShort: String = "%dm"
        internal set
    var playerStillWatchingTitle: String = "Are you still watching?"
        internal set
    var playerStillWatchingBody: String = "Up next: %s"
        internal set
    var playerStillWatchingContinue: String = "Continue Watching"
        internal set
    var playerStillWatchingExit: String = "Exit Player"
        internal set
    var statsPlayMethod: String = "Play Method: %s"
        internal set
    var statsPlayMethodDirectPlay: String = "Direct Play"
        internal set
    var statsPlayMethodDirectStream: String = "Direct Stream / Remux"
        internal set
    var statsPlayMethodTranscode: String = "Transcode"
        internal set
    var statsTranscodeReasons: String = "Reason: %s"
        internal set
    var statsVideoLine: String = "Video: %s"
        internal set
    var statsAudioLine: String = "Audio: %s"
        internal set
    var statsDecoderLine: String = "Decoder: %s"
        internal set
    var statsBufferDroppedLine: String = "Buffer: %.1fs • Dropped: %d"
        internal set
    var settingsSoftwareAudioTitle: String = "Software audio decoding"
        internal set
    var settingsSoftwareAudioDesc: String = "Decode AC3, E-AC3, DTS and TrueHD locally to PCM using FFmpeg so video can direct play without HDMI passthrough."
        internal set
    var settingsSubtitleModeTitle: String = "Subtitle mode"
        internal set
    var subtitleModeDefault: String = "Default"
        internal set
    var subtitleModeSmart: String = "Smart"
        internal set
    var subtitleModeOnlyForced: String = "Only Forced"
        internal set
    var subtitleModeAlways: String = "Always"
        internal set
    var subtitleModeNone: String = "None"
        internal set
    var settingsBingeLimitTitle: String = "\"Still Watching?\" prompt"
        internal set
    var settingsBingeLimitDesc: String = "Pause and ask after this many autoplayed episodes in a row."
        internal set
    var settingsBingeEpisodes: String = "%d episodes"
        internal set
    var settingsHomeBitrateTitle: String = "Home server streaming limit"
        internal set

    // ---- Phase 2: Next Up, Libraries, Playlists, Queues & Details Parity (0.9.3) ----
    var rowNextUp: String = "Next Up"
        internal set
    // Home row titles, resolved by row id on screen (the catalog builds English titles).
    var rowContinueWatching: String = "Continue Watching"
        internal set
    var rowReadyToWatch: String = "Ready to Watch • Your Reminders"
        internal set
    var rowGemsForYou: String = "Gems for You"
        internal set
    var rowTodaysTopPicks: String = "Today's Top Picks for You"
        internal set
    var rowAwardWinningTv: String = "Award-Winning TV Shows"
        internal set
    var rowTop10TvToday: String = "Top 10 TV Shows Today"
        internal set
    var rowTop10MoviesToday: String = "Top 10 Movies Today"
        internal set
    /** %s = country name. */
    var rowTop10TvIn: String = "Top 10 TV Shows in %s Today"
        internal set
    /** %s = country name. */
    var rowTop10MoviesIn: String = "Top 10 Movies in %s Today"
        internal set
    var rowBecauseYouWatched: String = "Because you watched %s"
        internal set
    var rowBecauseYouWatchedGeneric: String = "Because You Watched"
        internal set
    var rowSeasonalPicksGeneric: String = "Seasonal Picks"
        internal set
    var rowSeasonalRomance: String = "Date Night & Romance"
        internal set
    var rowSeasonalSummer: String = "Summer Blockbusters"
        internal set
    var rowSeasonalSpooky: String = "Spooky Season Picks"
        internal set
    var rowSeasonalAutumn: String = "Cozy Autumn & Thanksgiving Picks"
        internal set
    var rowSeasonalHoliday: String = "Holiday Favorites"
        internal set
    var rowSeasonalChristmas: String = "Christmas & Holiday Favorites"
        internal set
    var rowSeasonalHolidayRomCom: String = "Holiday Comedies & Romance"
        internal set
    var rowSeasonalHolidayFamily: String = "Holiday Classics for the Whole Family"
        internal set
    var rowSeasonalNewYears: String = "Ring in the New Year"
        internal set
    var rowSeasonalFreshStarts: String = "Fresh Starts & Feel-Good Picks"
        internal set
    var rowSeasonalWinter: String = "Winter Nights & Snowbound Thrills"
        internal set
    var rowSeasonalAwards: String = "Awards Season Spotlight"
        internal set
    var rowSeasonalValentines: String = "Valentine's Day & Date Night"
        internal set
    var rowSeasonalRomComs: String = "Swoon-Worthy Rom-Coms"
        internal set
    var rowSeasonalStPatricks: String = "St. Patrick's Day & Irish Favorites"
        internal set
    var rowSeasonalEaster: String = "Easter & Springtime Favorites"
        internal set
    var rowSeasonalSpring: String = "Springtime Feel-Good Picks"
        internal set
    var rowSeasonalMothersDay: String = "Mother's Day & Heartwarming Stories"
        internal set
    var rowSeasonalFathersDay: String = "Father's Day Favorites"
        internal set
    var rowSeasonalSummerEscapes: String = "Road Trips & Summer Escapes"
        internal set
    var rowSeasonalEarlyAutumn: String = "Back to School & Cozy Autumn"
        internal set
    var rowSeasonalSpookyThrillers: String = "Fright Night Classics & Thrillers"
        internal set
    var rowSeasonalSpookyFamily: String = "Spooky Fun for the Whole Family"
        internal set
    var rowSeasonalFamilyComedies: String = "Heartwarming Family Comedies"
        internal set
    var rowSeasonalAcclaimed: String = "Critically Acclaimed Films"
        internal set
    var rowNewOnDigital: String = "New on Digital & Streaming"
        internal set
    var rowRecentlyAdded: String = "Recently Added"
        internal set
    var rowNeedALaugh: String = "Need a Good Laugh?"
        internal set
    var rowAnimationCriticsLove: String = "Animation Critics Love"
        internal set
    var rowBlockbusterMovies: String = "Blockbuster Movies"
        internal set
    var rowMovieComedies: String = "Comedies"
        internal set
    var rowMovieActionAdventure: String = "Action & Adventure Movies"
        internal set
    var rowMovieHorror: String = "Horror Movies"
        internal set
    var rowMovieDrama: String = "Drama Movies"
        internal set
    var rowMovieFamilyAnimation: String = "Family Animation"
        internal set
    var rowMovieSciFi: String = "Sci-Fi Movies"
        internal set
    var rowAwardWinningTvDramas: String = "Award-Winning TV Dramas"
        internal set
    var rowThirtyMinuteHits: String = "In a Hurry? Try These 30-Minute Hits"
        internal set
    var rowImaginativeTv: String = "Imaginative TV Shows"
        internal set
    var rowFamiliarTvFavorites: String = "Familiar TV Favorites"
        internal set
    var rowTvComedies: String = "TV Comedies"
        internal set
    var rowNewOnLumen: String = "New on Lumen"
        internal set
    var rowTvCrime: String = "Crime TV Shows"
        internal set
    var rowAiringThisWeek: String = "New Episodes Coming This Week"
        internal set
    var rowComingToStreamingDvd: String = "Coming Soon to Streaming & DVD"
        internal set
    var rowComingSoonTv: String = "Coming Soon • TV Shows"
        internal set
    var rowWatchItAgain: String = "Watch It Again"
        internal set
    var rowLibraryMovies: String = "Movies in Your Library"
        internal set
    var rowLibraryShows: String = "TV Shows in Your Library"
        internal set
    /** %s = genre name. */
    var rowGenreInLibrary: String = "In Your Library • %s"
        internal set
    var rowGenreTop10Movies: String = "Top 10 %s Movies"
        internal set
    var rowGenreMoreMovies: String = "More %s Movies"
        internal set
    var rowGenreTop10Tv: String = "Top 10 %s TV Shows"
        internal set
    var rowGenreMoreTv: String = "More %s TV Shows"
        internal set
    /** %s = streaming service name. */
    var rowTop10OnService: String = "Top 10 on %s"
        internal set
    var rowTrendingNow: String = "Trending Now"
        internal set
    var rowJustAddedToServer: String = "Just Added to Your Server"
        internal set
    var rowSavedShows: String = "Saved TV Shows"
        internal set
    var rowSavedMovies: String = "Saved Movies"
        internal set
    var cardUpNext: String = "Up Next"
        internal set
    var settingsMergeNextUpTitle: String = "Merge Next Up into Continue Watching"
        internal set
    var settingsMergeNextUpDesc: String = "Show upcoming episodes alongside in-progress titles instead of a separate Next Up row."
        internal set
    var actionLibraries: String = "Libraries"
        internal set
    var librariesDialogTitle: String = "Your Libraries"
        internal set
    var librariesEmpty: String = "No video libraries found."
        internal set
    var libraryFolderView: String = "Folder View"
        internal set
    var libraryGridView: String = "All Titles"
        internal set
    var libraryFolderBadge: String = "FOLDER"
        internal set
    var playlistsSectionTitle: String = "Playlists"
        internal set
    var playlistsEmpty: String = "No playlists yet."
        internal set
    var playlistItemCount: String = "%d items"
        internal set
    var playlistCreateNew: String = "Create New Playlist"
        internal set
    var playlistNameHint: String = "Playlist name"
        internal set
    var playlistAddedFeedback: String = "Added to %s"
        internal set
    var playlistCreatedFeedback: String = "Created playlist %s"
        internal set
    var playlistRemovedFeedback: String = "Removed from playlist"
        internal set
    var actionAddToPlaylist: String = "Add to Playlist"
        internal set
    var actionRemoveFromPlaylist: String = "Remove from Playlist"
        internal set
    var actionPlayAll: String = "Play All"
        internal set
    var actionShuffle: String = "Shuffle"
        internal set
    var playerQueuePosition: String = "Queue %s"
        internal set
    var playerPreviousTrack: String = "Previous"
        internal set
    var actionPlayFromBeginning: String = "Play from Beginning"
        internal set
    var actionMarkSeasonWatched: String = "Mark Season Watched"
        internal set
    var actionMarkSeasonUnwatched: String = "Mark Season Unwatched"
        internal set
    var actionMediaInfo: String = "Media Info"
        internal set
    var mediaInfoDialogTitle: String = "Media Info"
        internal set
    var mediaInfoFile: String = "File"
        internal set
    var mediaInfoContainer: String = "Container"
        internal set
    var mediaInfoSize: String = "Size"
        internal set
    var mediaInfoBitrate: String = "Bitrate"
        internal set
    var mediaInfoStreams: String = "Streams"
        internal set
    var mediaInfoStreamVideo: String = "Video"
        internal set
    var mediaInfoStreamAudio: String = "Audio"
        internal set
    var mediaInfoStreamSubtitle: String = "Subtitle"
        internal set
    /** Season number, episode number, episode name. */
    var episodeCodeTitle: String = "S%1\$d E%2\$d · %3\$s"
        internal set
    var actionTrackPicker: String = "Audio & Subtitles"
        internal set
    var trackPickerTitle: String = "Select Audio & Subtitles"
        internal set
    var trackPickerPlayWithSelection: String = "Play with Selected Tracks"
        internal set
    var actionDeleteItem: String = "Delete from Server"
        internal set
    var deleteConfirmTitle: String = "Delete \"%s\"?"
        internal set
    var deleteConfirmBody: String = "This permanently deletes the media file from your Jellyfin server. This cannot be undone."
        internal set
    var deleteConfirmStep1: String = "Yes, I want to delete this"
        internal set
    var deleteConfirmStep2: String = "Confirm Permanent Delete"
        internal set
    var deleteSuccessFeedback: String = "Deleted from server"
        internal set
    var deleteFailed: String = "Failed to delete item"
        internal set
    var playlistAddFailed: String = "Failed to add to playlist"
        internal set
    var playlistCreateFailed: String = "Failed to create playlist"
        internal set
    var playlistWrongServer: String = "This title isn't on the server that holds your playlists."
        internal set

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
    var dvrPrePadding: String = "Start early"
        internal set
    var dvrPostPadding: String = "End late"
        internal set
    var dvrPaddingMinutes: String = "%dm"
        internal set
    var dvrRecordNewOnly: String = "New episodes only"
        internal set
    var dvrRecordAnyChannel: String = "Record on any channel"
        internal set
    var playerChannels: String = "Channels"
        internal set
    var playerChannelsTitle: String = "Live Channels"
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
    var playerNightModeHint: String = "Evens out loud scenes and quiet dialogue. Dolby and DTS sent to a receiver by passthrough are not changed."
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
    var settingsAudioDescriptionDesc: String = "Plays the described-video audio track in your language when a title has one."
        internal set
    var settingsTextSizeTitle: String = "Text size"
        internal set
    var settingsReduceMotionTitle: String = "Reduce motion"
        internal set
    var settingsReduceMotionDesc: String = "No zoom on focused cards and buttons, and no moving trailer previews on Home."
        internal set
    var settingsHighContrastTitle: String = "High-contrast focus"
        internal set
    var settingsHighContrastDesc: String = "A thicker, bright yellow outline around whatever has focus."
        internal set
    var playerAutoSkipCommercials: String = "Skip ad breaks & previews"
        internal set
    var playerReplayWithSubtitles: String = "Replay 10s with subtitles"
        internal set
    var errorHttpAuthRequired: String = "Authentication required (HTTP %d) — re-sign in to your profile or add a Seerr API Key in Server Settings"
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
    var settingsPersonalRowOrderDesc: String = "Rows you pick titles from move higher. Off when you set a custom order in Customize Home."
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
    var detailsRequestIntroUnreleased: String = "Not released yet (%s). Request it now and it'll be added automatically when it comes out."
        internal set
    var detailsRequestIntroUnreleasedNoDate: String = "This title isn't released yet. Request it now and it'll be added automatically when it comes out."
        internal set
    var detailsRequestIntroTheaters: String = "Currently in theaters. Request it now and it'll be added automatically when it comes to streaming."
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
}

val SupportedLanguages = listOf(
    "en" to "English",
    "es" to "Español",
    "fr" to "Français",
    "de" to "Deutsch",
    "ja" to "日本語"
)

fun stringsForLanguage(code: String): UiStrings = when (code.lowercase()) {
    "es" -> UiStrings(
        languageCode = "es",
        navHome = "Inicio",
        navShows = "Series",
        navMovies = "Películas",
        navCollections = "Colecciones",
        navLiveTv = "TV en Vivo",
        navNewAndPopular = "Novedades",
        navMyList = "Mi Lista",
        navSearch = "Buscar",
        navRequests = "Solicitudes",
        actionPlay = "Reproducir",
        actionResume = "Reanudar",
        actionRequestHd = "Solicitar HD",
        actionRequest4k = "Solicitar 4K",
        actionRequestMore = "Solicitar",
        actionTrailer = "Tráiler",
        actionMoreInfo = "Más Info",
        actionMarkWatched = "Marcar como Visto",
        actionMarkUnwatched = "Marcar No Visto",
        actionExternalPlayer = "Reproductor Externo",
        actionReportIssue = "Reportar Problema",
        actionCustomizeHome = "Personalizar Inicio",
        actionWatchTogether = "Ver Juntos",
        actionApprove = "Aprobar",
        actionDecline = "Rechazar",
        actionCancel = "Cancelar",
        labelExtras = "Extras y Especiales",
        labelVersions = "Versiones y Ediciones",
        labelChapters = "Capítulos",
        labelKidsLocked = "Solicitudes Bloqueadas (Modo Infantil)",

        // Settings (0.7)
        navSettings = "Ajustes",
        settingsTitle = "Ajustes",
        settingsPlaybackSection = "Reproducción",
        settingsMatchCapsTitle = "Adaptar a las capacidades de este TV",
        settingsMatchCapsDesc = "El servidor convierte lo que este dispositivo, TV o receptor no pueda reproducir: HDR en una pantalla SDR, DTS sin receptor o códecs no compatibles. Desactívalo solo si la reproducción se ve mal tras la detección.",
        settingsDetected = "Detectado",
        settingsPassthroughTitle = "Audio passthrough",
        settingsPassthroughDesc = "Envía el audio Dolby y DTS sin modificar a un receptor o barra de sonido compatible.",
        settingsDownmixTitle = "Mezcla estéreo",
        settingsDownmixDesc = "Convierte el sonido envolvente a 2.0 para los altavoces del TV o para ver de noche.",
        settingsFrameRateTitle = "Ajustar la frecuencia de imagen",
        settingsAutoSkipIntroTitle = "Saltar intros automáticamente",
        settingsAutoSkipRecapTitle = "Saltar resúmenes automáticamente",
        settingsAutoplayNextTitle = "Reproducir el siguiente episodio automáticamente",
        settingsSubtitlesSection = "Subtítulos",
        settingsSubtitleSize = "Tamaño del texto",
        settingsSubtitleColor = "Color del texto",
        settingsSubtitleBackground = "Fondo",
        settingsSubtitleEdge = "Estilo del borde",
        settingsSubtitlePosition = "Posición",
        settingsSubtitlePreview = "Así se verán los subtítulos.",
        settingsRemoteSection = "Control remoto",
        settingsRemoteTitle = "Permitir el control desde otras apps de Jellyfin",
        settingsRemoteDesc = "Muestra este TV en \"Reproducir en\" de Jellyfin en la web, móviles y ordenadores, y les permite pausar, avanzar o enviar mensajes.",
        settingsConnected = "Conectado al servidor",
        settingsConnecting = "Conectando...",
        settingsDisconnected = "Sin conexión",
        settingsDiagnosticsSection = "Ayuda y diagnóstico",
        settingsSendLogsTitle = "Enviar registros a mi servidor Jellyfin",
        settingsSendLogsDesc = "Guarda un informe (dispositivo, compatibilidad de reproducción, registro reciente de la app y último fallo) en tu propio servidor, en Panel > Registros. Los tokens de inicio de sesión se eliminan y no se envía nada a ningún otro sitio.",
        settingsSendingLogs = "Enviando...",
        settingsLogsSent = "Guardado en tu servidor como %s",
        settingsLogsDisabled = "Tu servidor no acepta registros de apps. Un administrador puede activar \"Permitir subida de registros de clientes\" en Panel > General.",
        settingsLogsFailed = "No se pudieron enviar los registros: %s",
        settingsCrashPending = "Lumen se cerró inesperadamente la última vez; se incluirá ese informe.",
        settingsServerSection = "Servidor y cuenta",
        settingsServerTitle = "Conexión al servidor",
        settingsServerDesc = "Direcciones de Jellyfin y Seerr, inicio de sesión y modo solo Jellyfin.",
        settingsAboutSection = "Acerca de",
        settingsVersion = "Versión %s",
        optionOn = "Activado",
        optionOff = "Desactivado",
        frameRateSeamless = "Solo sin cortes",
        frameRateAlways = "Siempre",
        sizeSmall = "Pequeño",
        sizeMedium = "Mediano",
        sizeLarge = "Grande",
        sizeExtraLarge = "Muy grande",
        backgroundNone = "Ninguno",
        backgroundLight = "Claro",
        backgroundMedium = "Medio",
        backgroundSolid = "Opaco",
        colorWhite = "Blanco",
        colorYellow = "Amarillo",
        colorCyan = "Cian",
        colorGreen = "Verde",
        colorGrey = "Gris claro",
        edgeOutline = "Contorno",
        edgeDropShadow = "Sombra",
        edgeRaised = "Relieve",
        edgeNone = "Ninguno",
        positionBottom = "Abajo",
        positionRaised = "Algo más arriba",
        positionHigh = "Arriba",
        crashPromptTitle = "Lumen se cerró inesperadamente",
        crashPromptBody = "¿Enviar un informe a tu servidor Jellyfin para que se pueda revisar el problema? Se queda en tu servidor.",
        crashPromptSend = "Enviar informe",
        crashPromptDismiss = "Ahora no",

        // Library browsing (0.7)
        libraryBrowseAll = "Ver todo",
        libraryAllMovies = "Todas las películas",
        libraryAllShows = "Todas las series",
        librarySort = "Ordenar",
        sortName = "A-Z",
        sortDateAdded = "Fecha de adición",
        sortReleased = "Fecha de estreno",
        sortRating = "Valoración",
        sortRandom = "Aleatorio",
        libraryFilterAll = "Todo",
        libraryFilterUnwatched = "No vistos",
        libraryFilterWatched = "Vistos",
        libraryFilterFavorites = "Favoritos",
        libraryAllGenres = "Todos los géneros",
        libraryGenre = "Género",
        libraryTitleCount = "%d títulos",
        libraryEmpty = "Nada coincide con estos filtros.",
        libraryJumpHint = "Ir a la letra",

        // DVR (0.7)
        dvrRecord = "Grabar",
        dvrRecordSeries = "Grabar serie",
        dvrCancelRecording = "Cancelar grabación",
        dvrCancelSeries = "Cancelar grabación de la serie",
        dvrScheduled = "Grabaciones programadas",
        dvrNoneScheduled = "No hay grabaciones programadas",
        dvrRecordingSet = "Grabación programada",
        dvrSeriesSet = "Grabación de la serie programada",
        dvrCancelled = "Grabación cancelada",
        dvrFailed = "No se pudo cambiar la grabación: %s",
        dvrRecordingBadge = "REC",
        dvrWatchLive = "Ver en directo",
        dvrProgramOptions = "Opciones del programa"
    ).apply {
        // Common (0.8)
        commonRetry = "Reintentar"
        commonGoBack = "Volver"
        commonBack = "Atrás"
        commonClose = "Cerrar"
        commonRefresh = "Actualizar"
        commonSave = "Guardar"
        commonSending = "Enviando..."
        commonActive = "Activo"
        commonDefault = "Por defecto"
        commonMovie = "Película"
        commonSeries = "Serie"
        commonTvSeries = "Serie"
        commonInLibrary = "En la biblioteca"
        commonDownloading = "Descargando"
        commonRequested = "Solicitado"
        commonMatchPercent = "%d%% de coincidencia"
        commonMinutesShort = "%d min"
        commonUnknownError = "Error desconocido"
        commonError = "Error"
        commonNoActiveProfile = "No hay ningún perfil activo."
        libraryLoadFailed = "No se pudo cargar la biblioteca"
        watchedUpdateFailed = "No se pudo actualizar el estado de visto: %s"
        myListUpdateFailed = "No se pudo actualizar Mi Lista: %s"
        requestNeedsSeerr = "Conecta Seerr en la configuración del servidor para enviar solicitudes."
        requestsLockedKids = "Las solicitudes están bloqueadas en el modo infantil de este perfil."
        requestFailed = "La solicitud falló: %s"
        requestedTitleFeedback = "Solicitado: \"%s\""
        requestedTitleQualityFeedback = "Solicitado: \"%1\$s\" (%2\$s)"
        requestedMissingOne = "Se solicitó 1 título que faltaba"
        requestedMissingMany = "Se solicitaron %d títulos que faltaban"
        requestedMissingInOne = "Se solicitó 1 título que faltaba de %s"
        requestedMissingInMany = "Se solicitaron %1\$d títulos que faltaban de %2\$s"
        requestsSubmitFailed = "No se pudieron enviar las solicitudes"

        // Details screen (0.8)
        detailsTitleNotFound = "Título no encontrado"
        detailsSeasonsEpisodes = "Temporadas y episodios"
        detailsPartOf = "Parte de %s"
        detailsRequestMissing = "Pedir los que faltan (%d)"
        detailsMoreLikeThis = "Títulos similares"
        detailsTrailersMore = "Tráileres y más"
        detailsCast = "Reparto"
        detailsPlayTrailer = "Ver tráiler"
        detailsPlayExtra = "Reproducir extra"
        detailsRequest4kMore = "Solicitar 4K / más"
        detailsRequestHd4k = "Solicitar HD / 4K"
        detailsInMyList = "En Mi Lista"
        detailsReminderSet = "Recordatorio activado"
        detailsRemindMe = "Recordármelo"
        detailsRemoveProgress = "Quitar progreso"
        detailsCancelRequest = "Cancelar solicitud"
        detailsTierAvailable = "%s disponible"
        detailsTierPartial = "%s parcial"
        detailsTierDownloading = "%s descargando"
        detailsTierRequested = "%s solicitado"
        detailsTierNotInLibrary = "%s no está en la biblioteca"
        detailsNotOnServer = "No está en el servidor"
        detailsRequestTitle = "Solicitar \"%s\""
        detailsRequestIntro = "Elige la calidad, el servidor Radarr/Sonarr, el perfil y la carpeta raíz:"
        detailsQualityHd = "HD (1080p)"
        detailsQuality4k = "4K Ultra HD (2160p)"
        detailsAlreadyInLibrary = "Ya está en la biblioteca"
        detailsAlreadyRequested = "Ya solicitado"
        detailsStandardProfile = "Perfil estándar de Radarr / Sonarr"
        details4kProfile = "Perfil 4K de Radarr / Sonarr"
        detailsLoadingProfiles = "Cargando perfiles de Radarr / Sonarr..."
        detailsSelectSeasons = "Elige temporadas (%d seleccionadas):"
        detailsSendRequest = "Enviar solicitud"
        detailsServer = "Servidor"
        detailsQualityProfile = "Perfil de calidad"
        detailsRootFolder = "Carpeta raíz"
        detailsIssueHint = "Describe el problema de reproducción o subtítulos (opcional)"
        detailsReporting = "Enviando..."
        detailsSubmitIssue = "Enviar problema"
        detailsLoadFailed = "No se pudieron cargar los detalles"
        detailsBlockedForProfile = "Este título no está disponible en este perfil."
        detailsRequestSent = "¡Solicitud enviada a Seerr!"
        detailsRequestCancelled = "Solicitud cancelada"
        detailsCancelFailed = "No se pudo cancelar: %s"
        detailsIssueNeedsSeerr = "Para informar de problemas se necesita Seerr."
        detailsIssueReported = "Problema notificado a Seerr"
        detailsIssueFailed = "No se pudo informar del problema: %s"
        detailsMarkedWatched = "Marcado como visto"
        detailsMarkedUnwatched = "Marcado como no visto"
        detailsOpeningExternalPlayer = "Abriendo el reproductor externo..."
        detailsNoExternalPlayer = "No hay ningún reproductor de vídeo externo compatible instalado"
        detailsExternalPlayerFailed = "Error del reproductor externo: %s"
        detailsAddedToMyList = "Añadido a Mi Lista"
        detailsRemovedFromMyList = "Quitado de Mi Lista"
        detailsReminderAdded = "Recordatorio activado para el estreno"
        detailsReminderRemoved = "Recordatorio eliminado"
        detailsRemovedFromContinue = "Quitado de Seguir viendo"
        issueVideo = "Problema de vídeo"
        issueAudio = "Audio desfasado / ausente"
        issueSubtitle = "Subtítulos"
        issueOther = "Otro"

        // Home screen (0.8)
        homeProfileFallback = "Perfil"
        homeLoadingHub = "Cargando tu inicio estilo %s…"
        homeMyListEmpty = "Tu lista está vacía"
        homeMyListEmptyHint = "Añade películas y series desde el banner principal o la ficha para encontrarlas aquí."
        homeNoTitlesMatch = "Ningún título coincide con \"%s\""
        homeNoTitlesMatchHint = "Vuelve a Todo o elige otro género para seguir explorando."
        homeNothingYet = "Aún no hay nada aquí"
        homeNothingYetHint = "Tus bibliotecas no devolvieron títulos. Usa Actualizar en el menú para volver a intentarlo."
        homeAppearance = "Apariencia"
        homeUpdate = "Actualización"
        homeAppUpdate = "Actualizar app"
        homeServers = "Servidores"
        homeFilterWatchNow = "Ver ahora"
        homeFilterRequestable = "Para solicitar"
        homeJellyfinOnlyMode = "Modo solo Jellyfin"
        homeKidsModeActive = "Modo infantil activo"
        homeSyncPlayChip = "SyncPlay: %s"
        homeRequestedDownloading = "Solicitado / descargando"
        homeAvailableToRequest = "Disponible para solicitar"
        homeRemoveFromMyList = "Quitar de Mi Lista"
        homeAddToMyList = "Añadir a Mi Lista"
        homeDetailsCastTrailers = "Detalles, reparto y tráileres"
        homeRemoveFromContinue = "Quitar de Seguir viendo"
        homeNoCollections = "No se encontraron colecciones de Jellyfin"
        homeNoCollectionsHint = "Crea colecciones (BoxSets) en Jellyfin para explorar sagas y completar aquí las secuelas que faltan."
        homeCollectionsSubtitle = "Explora tus colecciones de Jellyfin y descubre qué falta para completar cada saga."
        homeCollectionEmpty = "No hay títulos en esta colección."
        homeMissingFromLibrary = "Falta en la biblioteca"
        homeDetails = "Detalles"
        homeJustArrived = "Recién llegado • %s"
        homeJustArrivedBody = "Tu solicitud de Seerr ya se descargó y está lista para ver."
        homeDismiss = "Descartar"
        homeLoadFailed = "No se pudo cargar el catálogo"
        homePresetSwitched = "Estilo de interfaz cambiado a %s"
        homeLayoutSaved = "Diseño de Inicio guardado"
        homeMarkedWatched = "\"%s\" marcado como visto"
        homeMarkedUnwatched = "\"%s\" marcado como no visto"
        homeAddedToMyList = "\"%s\" añadido a Mi Lista"
        homeRemovedFromMyList = "\"%s\" quitado de Mi Lista"
        homeContinueRemoveFailed = "No se pudo quitar de Seguir viendo: %s"
        genreAll = "Todos los géneros"
        genreAction = "Acción"
        genreComedy = "Comedia"
        genreSciFi = "Ciencia ficción"
        genreHorrorMystery = "Terror y misterio"
        genreDrama = "Drama"
        genreCrime = "Crimen"
        genreThriller = "Suspense"
        genreDocumentary = "Documental"
        genreAnimation = "Animación"
        genreFamily = "Familiar"
        genreFantasy = "Fantasía"
        genreRomance = "Romance"
        genreReality = "Reality"
        genreKids = "Infantil"
        genreHistory = "Historia y guerra"
        genreMusic = "Música"
        actionPlayMovie = "Reproducir película"
        actionPlayShow = "Reproducir serie"
        homeCategories = "Categorías"
        homeCategoriesTitle = "Explorar categorías"
        homeContinueWatchingFor = "Seguir viendo para %s"
        badgeRecentlyAdded = "Recién añadido"
        badgeNewSeason = "Nueva temporada"
        badgeNewEpisode = "Nuevo episodio"
        upcomingTonight = "Esta noche"
        upcomingToday = "Hoy"
        upcomingTomorrow = "Mañana"
        upcomingInDays = "En %d días"
        upcomingDatePattern = "d MMM"
        upcomingNowInLibrary = "Ya en la biblioteca"
        upcomingDigital = "Digital"
        upcomingDisc = "DVD / Blu-ray"
        collectionOwnedOfTotal = "%1\$d de %2\$d en la biblioteca"
        collectionOwnedCount = "%d en la biblioteca"

        // Live TV guide (0.8)
        liveNoChannels = "No se encontraron canales de TV en vivo"
        liveNoChannelsHint = "Configura un sintonizador IPTV / HDHomeRun y una guía XMLTV en Panel de Jellyfin → TV en vivo."
        liveGuideTitle = "Guía de TV en vivo y grabaciones"
        liveChannelCount = "Canales: %d • Elige un canal para verlo en directo."
        liveStream = "Emisión en directo"
        liveOnNow = "AHORA • %s"
        liveUpNext = "A CONTINUACIÓN"
        liveTuneIn = "Sintonizar"
        liveDvrRecordings = "Grabaciones"

        // Customize Home dialog (0.8)
        customizeTitle = "Personalizar inicio • %s"
        customizePinLibraries = "Fijar bibliotecas de Jellyfin como filas de inicio"
        customizeStartupTab = "Pestaña de inicio"
        customizeHideReorder = "Ocultar / reordenar filas"
        customizeShow = "Mostrar"
        customizeHide = "Ocultar"
        customizeUp = "Subir"
        customizeDown = "Bajar"
        customizeSave = "Guardar diseño"

        // SyncPlay dialog (0.8)
        syncPlayTitle = "SyncPlay • Ver juntos"
        syncPlayDefaultRoom = "Noche de cine"
        syncPlayActiveRoom = "Sala activa: %s"
        syncPlayViewers = "Espectadores: %1\$d • %2\$s"
        syncPlayLeave = "Salir de la sala"
        syncPlayNewName = "Nombre de la nueva sala"
        syncPlayCreate = "Crear sala"
        syncPlayRooms = "Salas de SyncPlay activas en Jellyfin"
        syncPlayNoRooms = "Aún no hay salas activas. ¡Crea una arriba y empieza a ver!"
        syncPlayParticipants = "Participantes: %1\$d • %2\$s"
        syncPlayJoin = "Unirse"
        syncPlayStarted = "Sala de SyncPlay creada: %s"
        syncPlayUnavailable = "SyncPlay no disponible: %s"
        syncPlayCheckJellyfin = "Revisa Jellyfin"
        syncPlayJoined = "Te has unido a SyncPlay: %s"
        syncPlayRoomFallback = "Sala"
        syncPlayJoinFailed = "No se pudo unir a SyncPlay: %s"
        syncPlayLeft = "Has salido de la sala de SyncPlay"
        syncPlayLeaveFailed = "No se pudo salir de SyncPlay: %s"
        syncPlayGroupFallback = "Sesión conjunta"
        syncPlayNoticeLeft = "Has salido de la sesión conjunta"
        syncPlayNoticeAccessDenied = "Alguien del grupo no tiene acceso a este título"
        syncPlayNoticeUserJoined = "%s se ha unido a la sesión"
        syncPlayNoticeUserLeft = "%s ha salido de la sesión"
        syncPlayNoticeWaiting = "Esperando a que todos estén listos..."
        syncPlayStatePlaying = "Reproduciendo"
        syncPlayStatePaused = "En pausa"
        syncPlayStateIdle = "Inactivo"
        syncPlayStateWaiting = "Esperando"

        // App update dialog (0.8)
        updateAvailable = "Lumen %s disponible"
        updateReleaseLink = "Versión en GitHub: %s"
        updateDownloadAndInstall = "Descargar e instalar"
        updateInstallNow = "Instalar actualización"
        updateAllowPermission = "Permitir e instalar"
        updateRetry = "Reintentar descarga"
        updateDownloading = "Descargando actualización…"
        updateDownloadingPercent = "Descargando actualización… %1\$d%% (%2\$s / %3\$s)"
        updatePermissionHint = "Activa \"Instalar apps desconocidas\" para Lumen en los ajustes del TV y vuelve aquí para instalar."
        updateReadyHint = "Actualización descargada. Pulsa Instalar actualización si no se abrió el instalador."
        updateFailedPrefix = "Error al actualizar: %s"
        updateDownloadFailed = "Error en la descarga"
        updateInstallerUnavailable = "No se pudo abrir el instalador de paquetes de Android."
        updateAutoToggleLabel = "Actualizar automáticamente al abrir Lumen"
        updateAutoToggleDesc = "Descarga nuevas versiones al iniciar y pide confirmación para instalar"
        updateLater = "Más tarde"
        settingsUpdatesSection = "Actualizaciones"
        settingsAutoUpdateTitle = "Actualización automática"
        settingsAutoUpdateDesc = "Descarga automáticamente nuevas versiones al abrir Lumen y pide confirmación para instalar"
        settingsCheckUpdatesTitle = "Buscar actualizaciones"
        settingsCheckUpdatesDesc = "Versión actual: %s · Pulsa OK para buscar ahora"
        settingsCheckingUpdates = "Buscando actualizaciones…"
        settingsUpdateUpToDate = "Tienes la última versión (%s)"
        settingsUpdateFound = "Lumen %s está disponible · Pulsa OK para actualizar"
        settingsUpdateCheckFailed = "No se pudieron buscar actualizaciones ahora"

        // Player (0.8)
        playerSubtitleSyncHud = "Sincronía de subtítulos: %s"
        playerSkippedRecapUndo = "Resumen omitido • Deshacer"
        playerSkippedIntroUndo = "Intro omitida • Deshacer"
        playerSkipRecap = "Saltar resumen"
        playerSkipIntro = "Saltar intro"
        playerNextEpisode = "Siguiente episodio"
        playerPause = "Pausa"
        playerBack10 = "Retroceder 10 s"
        playerForward10 = "Avanzar 10 s"
        playerEpisodes = "Episodios"
        playerAudioSubtitles = "Audio y subtítulos"
        playerCaptions = "Subtítulos"
        playerAudio = "Audio"
        playerChapters = "Capítulos"
        playerCaptionStyle = "Estilo de subtítulos"
        playerNoSubtitles = "No hay pistas de subtítulos en esta reproducción"
        playerNoAudioTracks = "Pista de audio predeterminada"
        playerPlaybackSettings = "Ajustes de reproducción"
        playerVideoStream = "Vídeo"
        playerAudioInfo = "Audio: %s"
        playerQualityInfo = "Calidad: %1\$s • %2\$s"
        playerNextIn = "Siguiente episodio en %d s"
        playerUpNext = "A continuación"
        playerPlayNow = "Reproducir ahora"
        playerWatchCredits = "Ver créditos"
        playerLive = "EN VIVO"
        playerSeekPreview = "Vista previa de la posición"
        playerSelectEpisode = "Elige un episodio para reproducir"
        playerNotOnJellyfin = "No disponible en Jellyfin"
        playerNowPlaying = "Reproduciendo"
        playerChaptersCount = "Capítulos (%d)"
        playerAudioTracks = "Pistas de audio"
        playerAudioTrackN = "Audio %d"
        playerSubtitleTrackN = "Subtítulo %d"
        playerRemoteSubtitleFallback = "Subtítulo %s"
        playerChapterN = "Capítulo %d"
        playerTrailerResolveFailed = "No se pudo obtener el tráiler"
        playerInvalidItem = "ID de elemento no válido"
        playerNoProfile = "No hay ningún perfil de Jellyfin activo"
        playerInitFailed = "No se pudo iniciar la reproducción"
        playerTranscodeFallback = "Reproducción directa no compatible: se cambió a transcodificación HLS (%s)"
        playerStreamError = "Error al reproducir la transmisión"
        playerPlaybackError = "Error de reproducción: %s"
        playerErrorSignInAgain = "Vuelve a iniciar sesión en el servidor que tiene este título para reproducirlo"
        playerErrorNoEpisodes = "No se encontraron episodios reproducibles de %s"
        playerErrorNoSources = "Jellyfin no devolvió ninguna fuente reproducible"
        playerErrorNotSignedIn = "No has iniciado sesión en ese servidor"
        playerNoRemoteSubtitles = "No se encontraron subtítulos en línea para %s"
        playerSubtitleSearchFailed = "Error al buscar subtítulos: %s"
        playerSubtitleDownloaded = "Subtítulo descargado; recargando pista…"
        playerSubtitleDownloadFailed = "Error en la descarga: %s"
        playerSubtitleDownloads = "%d descargas"
        playerChannelBanner = "CANAL %1\$s · %2\$s"
        playerOpenWithExternal = "Abrir con un reproductor externo"
        playerAssEngine = "Motor de subtítulos ASS / SSA"
        playerAssTrackN = "Pista ASS n.º %s"
        playerSubtitleSync = "Sincronía de subtítulos (%s)"
        playerSubtitleSyncBitmap = "Solo subtítulos de texto: las pistas de imagen (PGS/VobSub) no se pueden desplazar."
        playerSearchSubtitles = "Buscar / descargar subtítulos"
        playerSearching = "Buscando…"
        playerSpeed = "Velocidad de reproducción"
        playerVideoQuality = "Calidad de vídeo"
        playerAudioRouting = "Cine en casa y salida de audio"
        playerPassthrough = "Audio passthrough (HDMI / Atmos / DTS)"
        playerDownmix = "Mezcla estéreo 2.0 (noche / barra de sonido)"
        playerAutomation = "Automatización y pantalla"
        playerSubtitleSize = "Tamaño de subtítulos"
        playerSubtitleBackground = "Fondo de subtítulos"
        playerStreamInfo = "Información de la transmisión"
        qualityAuto = "Auto (reproducción directa)"
        assStyled = "Con estilo (ASS)"
        assBurnIn = "Incrustado en servidor"
        assPlain = "Texto simple"

        // Profiles (0.8)
        profileDone = "Listo"
        profileManage = "Administrar perfiles"
        profileWhoIsWatching = "¿Quién está viendo?"
        profileSignInPassword = "Iniciar sesión con contraseña"
        profileQuickConnect = "Conexión rápida"
        profileQuickConnectHint = "Abre Jellyfin o Seerr en tu móvil u ordenador → Conexión rápida e introduce este código:"
        profileWaitingApproval = "Esperando aprobación…"
        profileDetectedAccounts = "Cuentas de Jellyfin detectadas:"
        profileUsername = "Usuario de Jellyfin"
        profilePassword = "Contraseña"
        profileSigningIn = "Iniciando sesión..."
        profileSignIn = "Iniciar sesión"
        profileUseQuickConnect = "Usar conexión rápida"
        profileUsePassword = "Usar contraseña"
        profileEnterPin = "Introduce el PIN de %s"
        profileSettingsTitle = "Ajustes del perfil • %s"
        profileTabAppearance = "Apariencia e idioma"
        profileTabTheater = "Cine en casa"
        profileTabKids = "Niños y PIN"
        profileUiPreset = "Estilo de interfaz"
        profileAppLanguage = "Idioma de la app"
        profileMetadataLanguage = "Idioma de metadatos / Seerr"
        profileAutoplayPreviews = "Reproducir avances automáticamente al navegar"
        profilePassthrough = "Audio passthrough por HDMI (TrueHD / DTS-HD / EAC3)"
        profileDownmix = "Mezcla estéreo (altavoces del TV / modo nocturno)"
        profileAssSubtitles = "Subtítulos de anime ASS / SSA"
        profilePreferredLanguage = "Idioma preferido de audio / subtítulos"
        profileAudioChip = "Audio: %s"
        profileSubtitleChip = "Subt.: %s"
        profileKidsMode = "Perfil infantil (control parental)"
        profileAllowKidsRequests = "Permitir solicitudes de Seerr en modo infantil"
        profileMaxRating = "Clasificación máxima permitida"
        ratingAll = "Todas las edades (sin restricciones)"
        ratingTeen = "Adolescentes (PG-13 / TV-14)"
        ratingFamily = "Familiar (PG / TV-PG)"
        ratingKids = "Solo niños (G / TV-Y)"
        profilePinLocked = "PIN del perfil (bloqueado)"
        profileSetPin = "Establecer PIN de 4 dígitos"
        profilePinNewPlaceholder = "•••• (nuevo PIN de 4 dígitos)"
        profilePinPlaceholder = "4 dígitos (opcional)"
        profileRemovePin = "Quitar PIN"
        profilePinInvalid = "El PIN debe tener exactamente 4 dígitos."
        profileConfirmDelete = "Confirmar eliminación"
        profileDelete = "Eliminar perfil"
        profileEdit = "Editar perfil"
        profilePinProtected = "Protegido con PIN"
        profileAdd = "Añadir perfil"
        profilePinIncorrect = "PIN incorrecto. Inténtalo de nuevo."
        profilePinLockedOut = "Demasiados intentos fallidos. Vuelve a intentarlo en %d s."
        profileInvalidCredentials = "Usuario o contraseña de Jellyfin incorrectos."
        profileSignInForbidden = "Inicio de sesión denegado (HTTP 403). Revisa los permisos de la cuenta."
        profileSignInFailed = "Error al iniciar sesión"
        profileQuickConnectDisabled = "La conexión rápida no está activada en este servidor; inicia sesión con tu contraseña abajo."
        profileQuickConnectExpired = "El código de conexión rápida caducó o el servidor dejó de responder; inicia sesión con tu contraseña o vuelve a la conexión rápida para obtener un código nuevo."

        // UI presets (0.8)
        presetPickerTitle = "Apariencia y estilo"
        presetPickerSubtitle = "Personaliza el diseño y el aspecto para %s"
        presetNetflixDesc = "Pestañas arriba • Cartelera alta • Números del Top 10 • Acento carmesí"
        presetAppleTvDesc = "Barra de cristal flotante • Portada a pantalla completa • Tarjetas panorámicas 16:9"
        presetDisneyDesc = "Barra superior • Fondo azul marino • Brillo azul eléctrico"

        // Requests screen (0.8)
        requestsTitle = "Solicitudes y descargas"
        requestsSubtitle = "Sigue tus películas y series solicitadas • Actualización automática"
        requestsSubtitleJellyfinOnly = "Las solicitudes no están configuradas • Conecta un servidor en Ajustes"
        requestsSeerrNotConnected = "Solicitudes no configuradas"
        requestsSeerrNotConnectedHint = "Pide al administrador que conecte Seerr en los ajustes del servidor para solicitar títulos nuevos."
        requestsEmpty = "Aún no hay solicitudes — busca cualquier película o serie para pedirla."
        requestsRequestedBy = "Solicitado por %1\$s • %2\$s"
        requestsFilterAvailable = "Listos"
        requestsLoadFailed = "No se pudieron cargar las solicitudes"
        requestsApproved = "Aprobado \"%s\""
        requestsDeclined = "Rechazado \"%s\""
        requestsApproveFailed = "No se pudo aprobar"
        requestsDeclineFailed = "No se pudo rechazar"

        // Search screen (0.8)
        searchVoicePrompt = "Busca películas, series o actores"
        searchPlaceholderSeerr = "Busca películas, series o actores..."
        searchPlaceholderLibrary = "Busca películas, series o actores..."
        searchVoice = "Búsqueda por voz"
        searchFilmography = "Filmografía • %s"
        searchGenreHeader = "Género • %s"
        searchClear = "Borrar"
        searchTopSearches = "Búsquedas populares"
        searchTypeHint = "Escribe el nombre de una película, serie o actor para buscar."
        searchNoMatches = "No se encontraron títulos."
        searchNoResults = "No hay resultados para \"%s\""
        searchPeople = "Personas"
        searchFilmographyFallback = "Filmografía"

        // Setup screen (0.8)
        setupTitle = "Configuración del servidor"
        setupUpdateReady = "Actualización %s lista"
        setupIntro = "Añade tu servidor Jellyfin (y, si quieres, un servidor de solicitudes Seerr v3+). Fuera de casa, las URL de la red local cambian automáticamente a las remotas."
        setupJellyfinUrl = "URL del servidor Jellyfin (principal / remota)"
        setupJellyfinUrlPlaceholder = "https://jellyfin.example.com o http://192.168.1.100:8096"
        setupJellyfinLocalUrl = "URL local de Jellyfin en LAN (opcional, respaldo)"
        setupJellyfinOnlyDesc = "Omite Seerr/Jellyseerr y explora directamente tu biblioteca de Jellyfin"
        setupSeerrUrl = "URL de Seerr v3+ / Jellyseerr (principal / remota)"
        setupSeerrLocalUrl = "URL local de Seerr en LAN (opcional, respaldo)"
        setupSeerrApiKey = "Clave API de Seerr (opcional, en los ajustes de Seerr)"
        setupSeerrApiKeyPlaceholder = "Déjalo vacío para iniciar sesión automáticamente con tu cuenta de Jellyfin"
        setupSelfSigned = "Confiar en certificados HTTPS autofirmados"
        setupSelfSignedDesc = "Útil para proxies inversos domésticos con certificados de una CA local"
        setupConnect = "Conectar y continuar"
        setupDiscovery = "Detección automática en la red"
        setupDiscoveryScanning = "Buscando servidores Jellyfin por UDP 7359…"
        setupDiscoveryNone = "Aún no se ha detectado ningún servidor. Pulsa Buscar para explorar tu red local."
        setupCompanion = "Configurar desde el móvil"
        setupCompanionHint = "¿Cansado de escribir URL con el mando? Escanea con tu móvil en la misma Wi-Fi para pegarlas directamente:"
        setupCompanionQr = "Código QR de configuración"
        setupCompanionOffline = "Conecta el TV a Wi-Fi o Ethernet para configurarlo desde el móvil."
        setupScanNetwork = "Buscar en la red"
        setupScanning = "Buscando…"
        setupScan = "Buscar"
        setupCompanionReceived = "¡Ajustes recibidos desde el móvil! Listo para conectar."
        setupJellyfinOnlyEnabled = "Modo solo Jellyfin activado (las solicitudes de Seerr son opcionales)"
        setupFoundServers = "Servidores Jellyfin en tu red: %d"
        setupSelectedServer = "Seleccionado: %1\$s (%2\$s)"
        setupNeedJellyfinUrl = "Introduce una URL de Jellyfin o elige un servidor encontrado."
        setupNeedSeerrUrl = "Introduce una URL de Seerr o activa el modo solo Jellyfin."
        setupTesting = "Probando las conexiones con los servidores..."
        setupConnected = "Conectado a %1\$s (%2\$s)"
        setupConnectionFailed = "Error de conexión: %s"
        setupCheckUrls = "Revisa las URL y la red"

        // Hero banner & cards (0.8)
        heroFilm = "PELÍCULA"
        heroTop10RankMovies = "#%d en películas hoy"
        heroTop10RankShows = "#%d en series hoy"
        heroSeries = "SERIE"
        heroFeaturedFilm = "PELÍCULA DESTACADA"
        heroFeaturedSeries = "SERIE DESTACADA"
        heroViewProgress = "Ver progreso"
        heroTogglePreviewAudio = "Activar o silenciar el audio"
        cardDownloading = "Descargando..."
        cardPartial = "Parcial"
        cardBadgePlay = "VER"
        cardBadgeRequest = "+ SOL"
        cardCollection = "COLECCIÓN"
        cardTopRank = "TOP %d"
        cardHoldOk = "Mantén OK"
        profileMenuSwitchProfile = "Cambiar de perfil"
        homeFilterAllTitles = "Todos los títulos"
        cardTimeLeft = "quedan %s"
        librarySortFilter = "Ordenar y filtrar"
        librarySortBy = "Ordenar por"
        libraryShow = "Mostrar"
        detailsMore = "Más"
        detailsTabEpisodes = "Episodios"
        detailsTabCollection = "Colección"
        profileParentPinName = "un perfil de adulto"
        serversSection = "Otros servidores"
        serversAddTitle = "Añadir otro servidor"
        serversAddDesc = "Une la biblioteca de Jellyfin de un amigo a Inicio, la búsqueda y tus bibliotecas. Las solicitudes, la TV en vivo y Ver Juntos siguen en tu propio servidor."
        serverStatusOnline = "Sesión iniciada como %s"
        serverStatusOffline = "No se puede conectar con este servidor ahora. Sus títulos se ocultan hasta que vuelva."
        serverStatusAuth = "Este servidor cerró tu sesión. Selecciónalo para volver a iniciar sesión."
        serverStatusNotSignedIn = "Este perfil no ha iniciado sesión aquí. Selecciónalo para iniciar sesión."
        serverBitrateTitle = "Límite de calidad de streaming para %s"
        serverBitrateNoLimit = "Sin límite"
        serverRemove = "Quitar %s"
        serverRemoveDesc = "Sus títulos desaparecen de este TV para todos los perfiles. No se elimina nada del servidor."
        serverRemoveConfirm = "Selecciona de nuevo para quitar %s"
        serverSignIn = "Iniciar sesión"
        serverSignInAgain = "Volver a iniciar sesión"
        serverReSignInTitle = "Vuelve a iniciar sesión en %s"
        serverReSignInBody = "Este servidor ya no acepta el inicio de sesión guardado (puede que la contraseña haya cambiado). Sus títulos se ocultan hasta que vuelvas a iniciar sesión. Todo lo demás sigue funcionando."
        serverReSignInLater = "Más tarde"
        addServerIntro = "Introduce la dirección del otro servidor Jellyfin. Si está en esta red, elígelo de la lista. Iniciarás sesión en el siguiente paso."
        addServerAddress = "Dirección del servidor"
        addServerLocalAddress = "Dirección en esta red (opcional)"
        addServerTrustSelfSigned = "Confiar en el certificado autofirmado de este servidor"
        addServerContinue = "Continuar"
        addServerChecking = "Comprobando..."
        addServerPhoneHint = "O escribe la dirección en tu móvil: escanea el código conectado a la misma red Wi-Fi."
        addServerSignInTitle = "Iniciar sesión en %s"
        addServerSignInHint = "Tu nombre de usuario de este perfil ya está rellenado. Introduce la contraseña de tu cuenta en este servidor. Solo se guarda el token de sesión, nunca la contraseña."
        addServerUsername = "Usuario"
        addServerPassword = "Contraseña"
        addServerSigningIn = "Iniciando sesión..."
        addServerUseQuickConnect = "Usar conexión rápida"
        addServerUsePassword = "Usar una contraseña"
        addServerQuickConnectHint = "En un dispositivo donde ya hayas iniciado sesión en %s, abre Conexión rápida e introduce este código:"
        addServerQuickConnectWaiting = "Esperando aprobación..."
        addServerSyncing = "Sesión iniciada. Añadiendo la biblioteca de %s..."
        addServerErrorUsername = "Introduce un nombre de usuario."
        addServerErrorCredentials = "No se pudo iniciar sesión como %s. Comprueba la contraseña, prueba con otro usuario o usa Conexión rápida."
        addServerErrorQuickConnect = "La conexión rápida no está disponible en este servidor. Inicia sesión con una contraseña."
        addServerErrorQuickConnectExpired = "El código de conexión rápida no se aprobó a tiempo. Vuelve a intentarlo o usa una contraseña."
        homeServerOffline = "%s no está disponible. Se muestra todo lo demás."
        homeServerNeedsSignIn = "%s necesita un nuevo inicio de sesión (Ajustes > Otros servidores)."
        homeNothingForProfileHint = "No hay nada clasificado para este perfil. Los títulos sin clasificación se ocultan en perfiles infantiles o con límite de edad."
        playerBurnInBadge = "Incrustados"
        playerForcedBadge = "Forzados"
        playerBitmapBurnInSection = "Subtítulos de imagen (Incrustar en servidor)"
        playerAudioSync = "Sincronización de audio (%s)"
        playerAudioSyncHud = "Sincronización de audio: %s"
        playerAudioSyncHint = "Se aplica al audio PCM decodificado (se omite con passthrough HDMI)."
        playerAspectRatio = "Relación de aspecto / Zoom"
        resizeModeFit = "Ajustar"
        resizeModeFill = "Rellenar / Recortar"
        resizeModeStretch = "Estirar"
        playerSleepTimer = "Temporizador de apagado"
        sleepTimerEndOfVideo = "Al terminar el video"
        sleepTimerHudSet = "Temporizador activado: %s"
        sleepTimerHudCancelled = "Temporizador cancelado"
        sleepTimerHudTriggered = "Temporizador finalizado — reproducción pausada"
        sleepTimerMinutesShort = "%dm"
        playerStillWatchingTitle = "¿Sigues viendo?"
        playerStillWatchingBody = "A continuación: %s"
        playerStillWatchingContinue = "Seguir viendo"
        playerStillWatchingExit = "Salir del reproductor"
        statsPlayMethod = "Método: %s"
        statsPlayMethodDirectPlay = "Reproducción directa"
        statsPlayMethodDirectStream = "Transmisión directa / Remux"
        statsPlayMethodTranscode = "Transcodificación"
        statsTranscodeReasons = "Motivo: %s"
        statsVideoLine = "Video: %s"
        statsAudioLine = "Audio: %s"
        statsDecoderLine = "Decodificador: %s"
        statsBufferDroppedLine = "Búfer: %.1fs • Perdidos: %d"
        settingsSoftwareAudioTitle = "Decodificación de audio por software"
        settingsSoftwareAudioDesc = "Decodifica AC3, E-AC3, DTS y TrueHD localmente a PCM con FFmpeg para reproducir video directamente sin passthrough HDMI."
        settingsSubtitleModeTitle = "Modo de subtítulos"
        subtitleModeDefault = "Predeterminado"
        subtitleModeSmart = "Inteligente"
        subtitleModeOnlyForced = "Solo forzados"
        subtitleModeAlways = "Siempre"
        subtitleModeNone = "Ninguno"
        settingsBingeLimitTitle = "Aviso \"¿Sigues viendo?\""
        settingsBingeLimitDesc = "Pausa y pregunta tras esta cantidad de episodios reproducidos automáticamente seguidos."
        settingsBingeEpisodes = "%d episodios"
        settingsHomeBitrateTitle = "Límite de bitrate del servidor principal"
        // Phase 2
        rowNextUp = "A continuación"
        rowContinueWatching = "Seguir viendo"
        rowReadyToWatch = "Listo para ver • Tus recordatorios"
        rowGemsForYou = "Joyas para ti"
        rowTodaysTopPicks = "Lo mejor de hoy para ti"
        rowAwardWinningTv = "Series premiadas"
        rowTop10TvToday = "Top 10 series hoy"
        rowTop10MoviesToday = "Top 10 películas hoy"
        rowTop10TvIn = "Top 10 series hoy · %s"
        rowTop10MoviesIn = "Top 10 películas hoy · %s"
        rowBecauseYouWatched = "Porque viste %s"
        rowBecauseYouWatchedGeneric = "Porque lo viste"
        rowSeasonalPicksGeneric = "Selección de temporada"
        rowSeasonalRomance = "Noche de cita y romance"
        rowSeasonalSummer = "Taquillazos de verano"
        rowSeasonalSpooky = "Para la temporada de miedo"
        rowSeasonalAutumn = "Otoño acogedor y Acción de Gracias"
        rowSeasonalHoliday = "Favoritas navideñas"
        rowSeasonalChristmas = "Navidad y favoritos de las fiestas"
        rowSeasonalHolidayRomCom = "Comedias y romance navideños"
        rowSeasonalHolidayFamily = "Clásicos navideños para toda la familia"
        rowSeasonalNewYears = "Para recibir el Año Nuevo"
        rowSeasonalFreshStarts = "Nuevos comienzos y buenas vibras"
        rowSeasonalWinter = "Noches de invierno y suspenso en la nieve"
        rowSeasonalAwards = "Especial temporada de premios"
        rowSeasonalValentines = "San Valentín y noche de cita"
        rowSeasonalRomComs = "Comedias románticas irresistibles"
        rowSeasonalStPatricks = "San Patricio y clásicos irlandeses"
        rowSeasonalEaster = "Pascua y favoritos de primavera"
        rowSeasonalSpring = "Buenas vibras de primavera"
        rowSeasonalMothersDay = "Día de la Madre e historias emotivas"
        rowSeasonalFathersDay = "Favoritos para el Día del Padre"
        rowSeasonalSummerEscapes = "Viajes por carretera y escapadas de verano"
        rowSeasonalEarlyAutumn = "Regreso a clases y otoño acogedor"
        rowSeasonalSpookyThrillers = "Clásicos de terror y suspenso"
        rowSeasonalSpookyFamily = "Sustitos divertidos en familia"
        rowSeasonalFamilyComedies = "Comedias familiares entrañables"
        rowSeasonalAcclaimed = "Películas aclamadas por la crítica"
        rowNewOnDigital = "Novedades en digital y streaming"
        rowRecentlyAdded = "Añadido recientemente"
        rowNeedALaugh = "¿Necesitas reírte?"
        rowAnimationCriticsLove = "Animación aclamada por la crítica"
        rowBlockbusterMovies = "Películas taquilleras"
        rowMovieComedies = "Comedias"
        rowMovieActionAdventure = "Películas de acción y aventura"
        rowMovieHorror = "Películas de terror"
        rowMovieDrama = "Películas dramáticas"
        rowMovieFamilyAnimation = "Animación familiar"
        rowMovieSciFi = "Películas de ciencia ficción"
        rowAwardWinningTvDramas = "Series dramáticas premiadas"
        rowThirtyMinuteHits = "¿Con prisa? Prueba estos éxitos de 30 minutos"
        rowImaginativeTv = "Series imaginativas"
        rowFamiliarTvFavorites = "Series favoritas de siempre"
        rowTvComedies = "Series de comedia"
        rowNewOnLumen = "Novedades en Lumen"
        rowTvCrime = "Series policíacas"
        rowAiringThisWeek = "Nuevos episodios esta semana"
        rowComingToStreamingDvd = "Próximamente en streaming y DVD"
        rowComingSoonTv = "Próximamente • Series"
        rowWatchItAgain = "Volver a ver"
        rowLibraryMovies = "Películas en tu biblioteca"
        rowLibraryShows = "Series en tu biblioteca"
        rowGenreInLibrary = "En tu biblioteca • %s"
        rowGenreTop10Movies = "Top 10 películas · %s"
        rowGenreMoreMovies = "Más películas · %s"
        rowGenreTop10Tv = "Top 10 series · %s"
        rowGenreMoreTv = "Más series · %s"
        rowTop10OnService = "Top 10 en %s"
        rowTrendingNow = "Tendencias ahora"
        rowJustAddedToServer = "Recién añadido a tu servidor"
        rowSavedShows = "Series guardadas"
        rowSavedMovies = "Películas guardadas"
        cardUpNext = "Siguiente"
        settingsMergeNextUpTitle = "Combinar A continuación en Seguir viendo"
        settingsMergeNextUpDesc = "Muestra los próximos episodios junto a los títulos en progreso en lugar de una fila separada."
        actionLibraries = "Bibliotecas"
        librariesDialogTitle = "Tus bibliotecas"
        librariesEmpty = "No se encontraron bibliotecas de video."
        libraryFolderView = "Vista de carpetas"
        libraryGridView = "Todos los títulos"
        libraryFolderBadge = "CARPETA"
        playlistsSectionTitle = "Listas de reproducción"
        playlistsEmpty = "Aún no hay listas de reproducción."
        playlistItemCount = "%d elementos"
        playlistCreateNew = "Crear nueva lista"
        playlistNameHint = "Nombre de la lista"
        playlistAddedFeedback = "Añadido a %s"
        playlistCreatedFeedback = "Lista creada: %s"
        playlistRemovedFeedback = "Eliminado de la lista"
        actionAddToPlaylist = "Añadir a lista"
        actionRemoveFromPlaylist = "Quitar de la lista"
        actionPlayAll = "Reproducir todo"
        actionShuffle = "Aleatorio"
        playerQueuePosition = "Cola %s"
        playerPreviousTrack = "Anterior"
        actionPlayFromBeginning = "Reproducir desde el principio"
        actionMarkSeasonWatched = "Marcar temporada como vista"
        actionMarkSeasonUnwatched = "Marcar temporada como no vista"
        actionMediaInfo = "Información multimedia"
        mediaInfoDialogTitle = "Información multimedia"
        mediaInfoFile = "Archivo"
        mediaInfoContainer = "Contenedor"
        mediaInfoSize = "Tamaño"
        mediaInfoBitrate = "Bitrate"
        mediaInfoStreams = "Pistas"
        mediaInfoStreamVideo = "Vídeo"
        mediaInfoStreamAudio = "Audio"
        mediaInfoStreamSubtitle = "Subtítulos"
        episodeCodeTitle = "S%1\$d E%2\$d · %3\$s"
        actionTrackPicker = "Audio y subtítulos"
        trackPickerTitle = "Seleccionar audio y subtítulos"
        trackPickerPlayWithSelection = "Reproducir con pistas seleccionadas"
        actionDeleteItem = "Eliminar del servidor"
        deleteConfirmTitle = "¿Eliminar \"%s\"?"
        deleteConfirmBody = "Esto elimina permanentemente el archivo multimedia de tu servidor Jellyfin. No se puede deshacer."
        deleteConfirmStep1 = "Sí, quiero eliminar esto"
        deleteConfirmStep2 = "Confirmar eliminación permanente"
        deleteSuccessFeedback = "Eliminado del servidor"
        deleteFailed = "No se pudo eliminar el elemento"
        playlistAddFailed = "No se pudo añadir a la lista"
        playlistCreateFailed = "No se pudo crear la lista"
        playlistWrongServer = "Este título no está en el servidor que guarda tus listas."
        liveViewList = "Lista"
        liveViewGrid = "Guía EPG"
        liveFilterAll = "Todos"
        liveFilterFavorites = "Favoritos"
        liveFilterMovies = "Películas"
        liveFilterSports = "Deportes"
        liveFilterNews = "Noticias"
        liveFilterKids = "Infantil"
        liveFilterEmpty = "Ningún canal coincide con este filtro"
        liveFavoriteAdd = "Marcar canal favorito"
        liveFavoriteRemove = "Quitar de favoritos"
        liveGridEarlier = "Antes"
        liveGridNow = "Ahora"
        liveGridLater = "Más tarde"
        liveNoProgramData = "Sin datos de guía"
        dvrPrePadding = "Empezar antes"
        dvrPostPadding = "Terminar después"
        dvrPaddingMinutes = "%d min"
        dvrRecordNewOnly = "Solo episodios nuevos"
        dvrRecordAnyChannel = "Grabar en cualquier canal"
        playerChannels = "Canales"
        playerChannelsTitle = "Canales en vivo"
        playerCinemaIntroBadge = "Intro de cine"
        playerSkipCinemaIntro = "Saltar intro"
        settingsLivingRoomSection = "Sala de estar"
        settingsScreensaverTitle = "Salvapantallas OLED"
        settingsScreensaverMinutes = "%d min"
        settingsCinemaIntrosTitle = "Intros de cine"
        settingsCinemaIntrosDesc = "Reproduce avances de Jellyfin antes de iniciar una película desde el principio."
        settingsThemeSongsTitle = "Temas musicales"
        settingsThemeSongsDesc = "Reproduce música ambiental suavemente en las páginas de detalles."
        screensaverWakeHint = "Pulsa cualquier tecla para despertar"
        playerSkipCredits = "Saltar créditos"
        playerSkipCommercial = "Saltar anuncios"
        playerSkipPreview = "Saltar avance"
        playerSkippedCommercialUndo = "Anuncios omitidos • Deshacer"
        playerSkippedPreviewUndo = "Avance omitido • Deshacer"
        playerNightMode = "Modo nocturno · Realzar diálogos"
        playerNightModeHint = "Equilibra escenas fuertes y diálogos bajos. No cambia el Dolby ni el DTS enviados a un receptor por passthrough."
        searchRecent = "Búsquedas recientes"
        searchClearRecent = "Borrar"
        playerYoureWatching = "Estás viendo"
        playerPausedLabel = "En pausa"
        playerMoreLikeThis = "Más títulos similares"
        actionRateLike = "Me gusta"
        actionRateDislike = "No es para mí"
        actionRateLiked = "Te gusta · Deshacer"
        actionRateDisliked = "No es para mí · Deshacer"
        detailsRatingSaved = "Gracias, lo tendremos en cuenta para elegir títulos para ti."
        detailsRatingCleared = "Valoración eliminada."
        detailsRatingFailed = "No se pudo guardar la valoración: %s"
        settingsAutoSkipCommercialsTitle = "Saltar anuncios y avances automáticamente"
        settingsAccessibilitySection = "Accesibilidad"
        settingsAudioDescriptionTitle = "Preferir audiodescripción"
        settingsAudioDescriptionDesc = "Reproduce la pista con audiodescripción en tu idioma cuando el título la tenga."
        settingsTextSizeTitle = "Tamaño del texto"
        settingsReduceMotionTitle = "Reducir movimiento"
        settingsReduceMotionDesc = "Sin zoom en tarjetas y botones enfocados, y sin avances en movimiento en Inicio."
        settingsHighContrastTitle = "Foco de alto contraste"
        settingsHighContrastDesc = "Un borde amarillo más grueso y brillante alrededor de lo enfocado."
        playerAutoSkipCommercials = "Saltar anuncios y avances"
        playerReplayWithSubtitles = "Repetir 10 s con subtítulos"
        errorHttpAuthRequired = "Se requiere autenticación (HTTP %d): vuelve a iniciar sesión en tu perfil o añade una clave API de Seerr en Ajustes del servidor"
        errorHttpNotFound = "El elemento no se encontró en el servidor (HTTP %d)"
        errorHttpAlreadyRequested = "Este título ya se ha solicitado (HTTP %d)"
        errorHttpServer = "Error del servidor (HTTP %d): comprueba que Jellyfin y Seerr funcionan correctamente"
        // 0.9.8
        rowTraktRecommended = "Recomendado para ti en Trakt"
        settingsTraktTitle = "Conectar Trakt"
        settingsTraktDesc = "Añade tus recomendaciones personales de Trakt a Inicio en este perfil."
        settingsTraktConnected = "Conectado. Pulsa para desconectar."
        settingsTraktCode = "En tu móvil, ve a %1\$s e introduce %2\$s. Pulsa para cancelar."
        settingsTraktExpired = "El código caducó. Pulsa para reintentar."
        settingsTraktDenied = "Se rechazó el inicio de sesión."
        settingsTraktFailed = "No se pudo conectar: %s"
        rowTopPicksFor = "Recomendaciones para %s"
        rowBecauseYouLiked = "Porque te gustó %s"
        rowUnwatchedInLibrary = "Sin ver en tu biblioteca"
        rowHiddenGems = "Joyas ocultas en tu servidor"
        rowForgottenInLibrary = "Añadido hace tiempo, sin empezar"
        rowShortTonight = "¿Poco tiempo? Películas de menos de 100 minutos"
        rowPopularHousehold = "Popular en tu hogar"
        rowDirectedBy = "Dirigido por %s"
        rowStarring = "Con %s"
        rateTitle = "Valorar"
        rateNotForMe = "No es para mí"
        rateLike = "Me gusta"
        rateLove = "¡Me encanta!"
        rateClear = "Quitar valoración"
        actionNotInterested = "No me interesa"
        rateSavedLike = "¡Gracias! Verás más como %s."
        rateSavedLove = "¡Te encanta! %s guiará tus recomendaciones."
        rateSavedDislike = "Entendido. Verás menos como %s."
        rateCleared = "Valoración quitada"
        rateFailed = "No se pudo guardar: %s"
        notInterestedFeedback = "%s ya no se recomendará"
        settingsRecommendationsSection = "Recomendaciones"
        settingsPersonalRowOrderTitle = "Ordenar filas de Inicio según lo que veo"
        settingsPersonalRowOrderDesc = "Las filas que más usas suben. Se desactiva si eliges un orden en Personalizar Inicio."
        settingsResetTasteTitle = "Restablecer recomendaciones"
        settingsResetTasteDesc = "Olvida las valoraciones, los títulos \"No me interesa\" y el historial de filas de este perfil."
        settingsResetTasteConfirm = "Pulsa de nuevo para restablecer."
        settingsResetTasteDone = "Recomendaciones restablecidas."
        upcomingDateWithYearPattern = "d MMM yyyy"
        statusNotReleasedYet = "Aún no estrenado"
        statusNotReleasedWithDate = "Aún no estrenado · %s"
        statusReleasesDate = "Estreno: %s"
        statusInTheaters = "En cines · Aún no en streaming"
        statusInTheatersWithDate = "En cines · En streaming %s"
        statusSearchingForDownload = "Buscando descarga…"
        statusWaitingForApproval = "Esperando aprobación"
        statusWaitingApprovalWithDate = "Esperando aprobación · Estreno %s"
        statusReadyToWatch = "Listo para ver"
        statusReadyToWatch4k = "Listo para ver (4K)"
        statusSomeEpisodesReady = "Algunos episodios listos"
        statusPartiallyReady = "Parcialmente listo"
        statusDeclined = "Rechazado"
        statusAirsDate = "Se emite %s"
        statusComingSoon = "Próximamente"
        statusRequestedWaitingRelease = "Solicitado · Esperando estreno"
        statusRequestedWaitingStreaming = "Solicitado · Esperando streaming"
        detailsTierSearching = "Buscando %s"
        detailsRequestForRelease = "Pedir para el estreno"
        detailsRequestMoreSeasons = "Pedir más temporadas"
        detailsRequestIntroUnreleased = "Aún no se ha estrenado (%s). Pídelo ahora y se añadirá automáticamente cuando salga."
        detailsRequestIntroUnreleasedNoDate = "Este título aún no se ha estrenado. Pídelo ahora y se añadirá automáticamente cuando salga."
        detailsRequestIntroTheaters = "Actualmente en cines. Pídelo ahora y se añadirá automáticamente cuando llegue a streaming."
        detailsRequestSentUnreleased = "¡Solicitado! Se añadirá automáticamente cuando se estrene."
        detailsAdvancedOptions = "Opciones avanzadas"
        detailsHideAdvancedOptions = "Ocultar opciones avanzadas"
        detailsSelectAllMissing = "Solo faltantes"
        detailsSelectAllSeasons = "Todas"
        detailsEpisodePressToRequest = "Pulsa OK para pedir"
        detailsAlreadyRequestedAirs = "Ya solicitado — se emite %s"
        detailsAlreadyRequestedSoon = "Ya solicitado — próximamente"
        requestsEmptyDownloading = "No hay descargas en curso ahora mismo."
        requestsEmptyPending = "No hay solicitudes en espera."
        requestsEmptyAvailable = "Aún no hay títulos solicitados listos."
        requestsShowAll = "Ver todas las solicitudes"
        requestsOpenToWatch = "Abrir para ver"
        requestsViewDetails = "Ver detalles"
        searchMoviesAndShows = "Películas y series"
        searchNoResultsHint = "Prueba con otra búsqueda o elige una categoría arriba."
        searchClearText = "Borrar búsqueda"
        profileSelectHint = "Elige tu perfil para empezar a ver"
        profileManageHint = "Elige un perfil para editar sus ajustes, idioma o PIN"
    }
    "fr" -> UiStrings(
        languageCode = "fr",
        navHome = "Accueil",
        navShows = "Séries",
        navMovies = "Films",
        navCollections = "Collections",
        navLiveTv = "TV en Direct",
        navNewAndPopular = "Nouveautés",
        navMyList = "Ma Liste",
        navSearch = "Rechercher",
        navRequests = "Demandes",
        actionPlay = "Lire",
        actionResume = "Reprendre",
        actionRequestHd = "Demander HD",
        actionRequest4k = "Demander 4K",
        actionRequestMore = "Demander",
        actionTrailer = "Bande-annonce",
        actionMoreInfo = "Plus d'infos",
        actionMarkWatched = "Marquer comme Vu",
        actionMarkUnwatched = "Marquer Non Vu",
        actionExternalPlayer = "Lecteur Externe",
        actionReportIssue = "Signaler un Problème",
        actionCustomizeHome = "Personnaliser l'Accueil",
        actionWatchTogether = "Regarder Ensemble",
        actionApprove = "Approuver",
        actionDecline = "Refuser",
        actionCancel = "Annuler",
        labelExtras = "Bonus et Suppléments",
        labelVersions = "Versions et Éditions",
        labelChapters = "Chapitres",
        labelKidsLocked = "Demandes Verrouillées (Mode Enfant)",

        // Settings (0.7)
        navSettings = "Paramètres",
        settingsTitle = "Paramètres",
        settingsPlaybackSection = "Lecture",
        settingsMatchCapsTitle = "Adapter aux capacités de ce téléviseur",
        settingsMatchCapsDesc = "Le serveur convertit ce que ce boîtier, ce téléviseur ou l'ampli ne peut pas lire : HDR sur un écran SDR, DTS sans ampli, codecs manquants. Ne désactivez cette option que si la lecture semble incorrecte après la détection.",
        settingsDetected = "Détecté",
        settingsPassthroughTitle = "Audio passthrough",
        settingsPassthroughDesc = "Envoie le son Dolby et DTS intact vers un ampli ou une barre de son compatible.",
        settingsDownmixTitle = "Mixage stéréo",
        settingsDownmixDesc = "Réduit le son surround en 2.0 pour les haut-parleurs du téléviseur ou l'écoute de nuit.",
        settingsFrameRateTitle = "Adapter la fréquence d'images",
        settingsAutoSkipIntroTitle = "Passer les génériques automatiquement",
        settingsAutoSkipRecapTitle = "Passer les résumés automatiquement",
        settingsAutoplayNextTitle = "Lire l'épisode suivant automatiquement",
        settingsSubtitlesSection = "Sous-titres",
        settingsSubtitleSize = "Taille du texte",
        settingsSubtitleColor = "Couleur du texte",
        settingsSubtitleBackground = "Arrière-plan",
        settingsSubtitleEdge = "Style des contours",
        settingsSubtitlePosition = "Position",
        settingsSubtitlePreview = "Voici l'aspect des sous-titres.",
        settingsRemoteSection = "Contrôle à distance",
        settingsRemoteTitle = "Autoriser le contrôle depuis d'autres applis Jellyfin",
        settingsRemoteDesc = "Affiche ce téléviseur dans « Lire sur » de Jellyfin sur le web, les téléphones et les ordinateurs, qui peuvent alors mettre en pause, naviguer ou envoyer des messages.",
        settingsConnected = "Connecté au serveur",
        settingsConnecting = "Connexion...",
        settingsDisconnected = "Non connecté",
        settingsDiagnosticsSection = "Aide et diagnostic",
        settingsSendLogsTitle = "Envoyer les journaux à mon serveur Jellyfin",
        settingsSendLogsDesc = "Enregistre un rapport (appareil, compatibilité de lecture, journal récent de l'appli, dernier plantage) sur votre propre serveur, dans Tableau de bord > Journaux. Les jetons de connexion sont retirés et rien n'est envoyé ailleurs.",
        settingsSendingLogs = "Envoi...",
        settingsLogsSent = "Enregistré sur votre serveur sous %s",
        settingsLogsDisabled = "Votre serveur n'accepte pas les journaux d'applis. Un administrateur peut activer « Autoriser l'envoi des journaux client » dans Tableau de bord > Général.",
        settingsLogsFailed = "Impossible d'envoyer les journaux : %s",
        settingsCrashPending = "Lumen s'est fermé de façon inattendue la dernière fois ; ce rapport sera inclus.",
        settingsServerSection = "Serveur et compte",
        settingsServerTitle = "Connexion au serveur",
        settingsServerDesc = "Adresses Jellyfin et Seerr, connexion et mode Jellyfin uniquement.",
        settingsAboutSection = "À propos",
        settingsVersion = "Version %s",
        optionOn = "Activé",
        optionOff = "Désactivé",
        frameRateSeamless = "Sans coupure uniquement",
        frameRateAlways = "Toujours",
        sizeSmall = "Petit",
        sizeMedium = "Moyen",
        sizeLarge = "Grand",
        sizeExtraLarge = "Très grand",
        backgroundNone = "Aucun",
        backgroundLight = "Léger",
        backgroundMedium = "Moyen",
        backgroundSolid = "Opaque",
        colorWhite = "Blanc",
        colorYellow = "Jaune",
        colorCyan = "Cyan",
        colorGreen = "Vert",
        colorGrey = "Gris clair",
        edgeOutline = "Contour",
        edgeDropShadow = "Ombre portée",
        edgeRaised = "Relief",
        edgeNone = "Aucun",
        positionBottom = "En bas",
        positionRaised = "Surélevé",
        positionHigh = "En haut",
        crashPromptTitle = "Lumen s'est fermé de façon inattendue",
        crashPromptBody = "Envoyer un rapport à votre serveur Jellyfin pour que le problème puisse être analysé ? Il reste sur votre serveur.",
        crashPromptSend = "Envoyer le rapport",
        crashPromptDismiss = "Plus tard",

        // Library browsing (0.7)
        libraryBrowseAll = "Tout parcourir",
        libraryAllMovies = "Tous les films",
        libraryAllShows = "Toutes les séries",
        librarySort = "Trier",
        sortName = "A-Z",
        sortDateAdded = "Date d'ajout",
        sortReleased = "Date de sortie",
        sortRating = "Note",
        sortRandom = "Aléatoire",
        libraryFilterAll = "Tout",
        libraryFilterUnwatched = "Non vus",
        libraryFilterWatched = "Vus",
        libraryFilterFavorites = "Favoris",
        libraryAllGenres = "Tous les genres",
        libraryGenre = "Genre",
        libraryTitleCount = "%d titres",
        libraryEmpty = "Aucun titre ne correspond à ces filtres.",
        libraryJumpHint = "Aller à la lettre",

        // DVR (0.7)
        dvrRecord = "Enregistrer",
        dvrRecordSeries = "Enregistrer la série",
        dvrCancelRecording = "Annuler l'enregistrement",
        dvrCancelSeries = "Annuler l'enregistrement de la série",
        dvrScheduled = "Enregistrements programmés",
        dvrNoneScheduled = "Aucun enregistrement programmé",
        dvrRecordingSet = "Enregistrement programmé",
        dvrSeriesSet = "Enregistrement de la série programmé",
        dvrCancelled = "Enregistrement annulé",
        dvrFailed = "Impossible de modifier l'enregistrement : %s",
        dvrRecordingBadge = "REC",
        dvrWatchLive = "Regarder en direct",
        dvrProgramOptions = "Options du programme"
    ).apply {
        // Common (0.8)
        commonRetry = "Réessayer"
        commonGoBack = "Retour"
        commonBack = "Retour"
        commonClose = "Fermer"
        commonRefresh = "Actualiser"
        commonSave = "Enregistrer"
        commonSending = "Envoi..."
        commonActive = "Actif"
        commonDefault = "Par défaut"
        commonMovie = "Film"
        commonSeries = "Série"
        commonTvSeries = "Série TV"
        commonInLibrary = "Dans la bibliothèque"
        commonDownloading = "En téléchargement"
        commonRequested = "Demandé"
        commonMatchPercent = "%d%% de correspondance"
        commonMinutesShort = "%d min"
        commonUnknownError = "Erreur inconnue"
        commonError = "Erreur"
        commonNoActiveProfile = "Aucun profil actif."
        libraryLoadFailed = "Impossible de charger la bibliothèque"
        watchedUpdateFailed = "Impossible de mettre à jour le statut de visionnage : %s"
        myListUpdateFailed = "Impossible de mettre à jour Ma Liste : %s"
        requestNeedsSeerr = "Connectez Seerr dans les paramètres du serveur pour envoyer des demandes."
        requestsLockedKids = "Les demandes sont verrouillées en mode enfant pour ce profil."
        requestFailed = "Échec de la demande : %s"
        requestedTitleFeedback = "Demande envoyée : « %s »"
        requestedTitleQualityFeedback = "Demande envoyée : « %1\$s » (%2\$s)"
        requestedMissingOne = "1 titre manquant demandé"
        requestedMissingMany = "%d titres manquants demandés"
        requestedMissingInOne = "1 titre manquant demandé dans %s"
        requestedMissingInMany = "%1\$d titres manquants demandés dans %2\$s"
        requestsSubmitFailed = "Impossible d'envoyer les demandes"

        // Details screen (0.8)
        detailsTitleNotFound = "Titre introuvable"
        detailsSeasonsEpisodes = "Saisons et épisodes"
        detailsPartOf = "Fait partie de %s"
        detailsRequestMissing = "Demander les manquants (%d)"
        detailsMoreLikeThis = "Titres similaires"
        detailsTrailersMore = "Bandes-annonces et plus"
        detailsCast = "Distribution"
        detailsPlayTrailer = "Lire la bande-annonce"
        detailsPlayExtra = "Lire le bonus"
        detailsRequest4kMore = "Demander 4K / plus"
        detailsRequestHd4k = "Demander HD / 4K"
        detailsInMyList = "Dans Ma Liste"
        detailsReminderSet = "Rappel activé"
        detailsRemindMe = "Me le rappeler"
        detailsRemoveProgress = "Effacer la progression"
        detailsCancelRequest = "Annuler la demande"
        detailsTierAvailable = "%s disponible"
        detailsTierPartial = "%s partiel"
        detailsTierDownloading = "%s en téléchargement"
        detailsTierRequested = "%s demandé"
        detailsTierNotInLibrary = "%s absent de la bibliothèque"
        detailsNotOnServer = "Absent du serveur"
        detailsRequestTitle = "Demander « %s »"
        detailsRequestIntro = "Choisissez la qualité, le serveur Radarr/Sonarr, le profil et le dossier racine :"
        detailsQualityHd = "HD (1080p)"
        detailsQuality4k = "4K Ultra HD (2160p)"
        detailsAlreadyInLibrary = "Déjà dans la bibliothèque"
        detailsAlreadyRequested = "Déjà demandé"
        detailsStandardProfile = "Profil Radarr / Sonarr standard"
        details4kProfile = "Profil Radarr / Sonarr 4K"
        detailsLoadingProfiles = "Chargement des profils Radarr / Sonarr..."
        detailsSelectSeasons = "Choisir les saisons (%d sélectionnées) :"
        detailsSendRequest = "Envoyer la demande"
        detailsServer = "Serveur"
        detailsQualityProfile = "Profil de qualité"
        detailsRootFolder = "Dossier racine"
        detailsIssueHint = "Décrivez le problème de lecture ou de sous-titres (facultatif)"
        detailsReporting = "Envoi..."
        detailsSubmitIssue = "Signaler"
        detailsLoadFailed = "Impossible de charger les détails"
        detailsBlockedForProfile = "Ce titre n'est pas disponible sur ce profil."
        detailsRequestSent = "Demande envoyée à Seerr !"
        detailsRequestCancelled = "Demande annulée"
        detailsCancelFailed = "Échec de l'annulation : %s"
        detailsIssueNeedsSeerr = "Le signalement de problèmes nécessite Seerr."
        detailsIssueReported = "Problème signalé à Seerr"
        detailsIssueFailed = "Impossible de signaler le problème : %s"
        detailsMarkedWatched = "Marqué comme vu"
        detailsMarkedUnwatched = "Marqué comme non vu"
        detailsOpeningExternalPlayer = "Ouverture du lecteur externe..."
        detailsNoExternalPlayer = "Aucun lecteur vidéo externe compatible n'est installé"
        detailsExternalPlayerFailed = "Échec du lecteur externe : %s"
        detailsAddedToMyList = "Ajouté à Ma Liste"
        detailsRemovedFromMyList = "Retiré de Ma Liste"
        detailsReminderAdded = "Rappel activé pour la sortie"
        detailsReminderRemoved = "Rappel supprimé"
        detailsRemovedFromContinue = "Retiré de Reprendre la lecture"
        issueVideo = "Problème vidéo"
        issueAudio = "Audio décalé / absent"
        issueSubtitle = "Sous-titres"
        issueOther = "Autre"

        // Home screen (0.8)
        homeProfileFallback = "Profil"
        homeLoadingHub = "Chargement de votre accueil style %s…"
        homeMyListEmpty = "Votre liste est vide"
        homeMyListEmptyHint = "Ajoutez des films et des séries depuis la bannière ou la fiche détaillée pour les retrouver ici."
        homeNoTitlesMatch = "Aucun titre pour « %s »"
        homeNoTitlesMatchHint = "Revenez à Tout ou choisissez un autre genre pour continuer."
        homeNothingYet = "Rien à afficher pour l'instant"
        homeNothingYetHint = "Vos bibliothèques n'ont renvoyé aucun titre. Utilisez Actualiser dans le menu pour réessayer."
        homeAppearance = "Apparence"
        homeUpdate = "Mise à jour"
        homeAppUpdate = "Mise à jour"
        homeServers = "Serveurs"
        homeFilterWatchNow = "Regarder"
        homeFilterRequestable = "À demander"
        homeJellyfinOnlyMode = "Mode Jellyfin uniquement"
        homeKidsModeActive = "Mode enfant actif"
        homeSyncPlayChip = "SyncPlay : %s"
        homeRequestedDownloading = "Demandé / en téléchargement"
        homeAvailableToRequest = "Disponible à la demande"
        homeRemoveFromMyList = "Retirer de Ma Liste"
        homeAddToMyList = "Ajouter à Ma Liste"
        homeDetailsCastTrailers = "Détails, distribution et bandes-annonces"
        homeRemoveFromContinue = "Retirer de Reprendre la lecture"
        homeNoCollections = "Aucune collection Jellyfin trouvée"
        homeNoCollectionsHint = "Créez des collections (BoxSets) dans Jellyfin pour parcourir les sagas et compléter ici les suites manquantes."
        homeCollectionsSubtitle = "Parcourez vos collections Jellyfin et découvrez les titres manquants pour compléter chaque saga."
        homeCollectionEmpty = "Aucun titre dans cette collection."
        homeMissingFromLibrary = "Absent de la bibliothèque"
        homeDetails = "Détails"
        homeJustArrived = "Nouveauté • %s"
        homeJustArrivedBody = "Votre demande Seerr est téléchargée et prête à être regardée."
        homeDismiss = "Ignorer"
        homeLoadFailed = "Impossible de charger le catalogue"
        homePresetSwitched = "Style d'interface changé : %s"
        homeLayoutSaved = "Disposition de l'accueil enregistrée"
        homeMarkedWatched = "« %s » marqué comme vu"
        homeMarkedUnwatched = "« %s » marqué comme non vu"
        homeAddedToMyList = "« %s » ajouté à Ma Liste"
        homeRemovedFromMyList = "« %s » retiré de Ma Liste"
        homeContinueRemoveFailed = "Impossible de retirer de Reprendre la lecture : %s"
        genreAll = "Tous les genres"
        genreAction = "Action"
        genreComedy = "Comédie"
        genreSciFi = "Science-fiction"
        genreHorrorMystery = "Horreur et mystère"
        genreDrama = "Drame"
        genreCrime = "Policier"
        genreThriller = "Thriller"
        genreDocumentary = "Documentaire"
        genreAnimation = "Animation"
        genreFamily = "Famille"
        genreFantasy = "Fantastique"
        genreRomance = "Romance"
        genreReality = "Téléréalité"
        genreKids = "Enfants"
        genreHistory = "Histoire et guerre"
        genreMusic = "Musique"
        actionPlayMovie = "Lire le film"
        actionPlayShow = "Lire la série"
        homeCategories = "Catégories"
        homeCategoriesTitle = "Parcourir les catégories"
        homeContinueWatchingFor = "Reprendre la lecture pour %s"
        badgeRecentlyAdded = "Ajouté récemment"
        badgeNewSeason = "Nouvelle saison"
        badgeNewEpisode = "Nouvel épisode"
        upcomingTonight = "Ce soir"
        upcomingToday = "Aujourd'hui"
        upcomingTomorrow = "Demain"
        upcomingInDays = "Dans %d jours"
        upcomingDatePattern = "d MMM"
        upcomingNowInLibrary = "Dans la bibliothèque"
        upcomingDigital = "Numérique"
        upcomingDisc = "DVD / Blu-ray"
        collectionOwnedOfTotal = "%1\$d sur %2\$d dans la bibliothèque"
        collectionOwnedCount = "%d dans la bibliothèque"

        // Live TV guide (0.8)
        liveNoChannels = "Aucune chaîne TV en direct trouvée"
        liveNoChannelsHint = "Configurez un tuner IPTV / HDHomeRun et un guide XMLTV dans Tableau de bord Jellyfin → TV en direct."
        liveGuideTitle = "Guide TV en direct et enregistrements"
        liveChannelCount = "Chaînes : %d • Choisissez une chaîne pour la regarder en direct."
        liveStream = "Direct"
        liveOnNow = "EN CE MOMENT • %s"
        liveUpNext = "ENSUITE"
        liveTuneIn = "Regarder"
        liveDvrRecordings = "Enregistrements"

        // Customize Home dialog (0.8)
        customizeTitle = "Personnaliser l'accueil • %s"
        customizePinLibraries = "Épingler des bibliothèques Jellyfin en rangées"
        customizeStartupTab = "Onglet au démarrage"
        customizeHideReorder = "Masquer / réorganiser les rangées"
        customizeShow = "Afficher"
        customizeHide = "Masquer"
        customizeUp = "Monter"
        customizeDown = "Descendre"
        customizeSave = "Enregistrer"

        // SyncPlay dialog (0.8)
        syncPlayTitle = "SyncPlay • Regarder ensemble"
        syncPlayDefaultRoom = "Soirée ciné"
        syncPlayActiveRoom = "Salon actif : %s"
        syncPlayViewers = "Spectateurs : %1\$d • %2\$s"
        syncPlayLeave = "Quitter le salon"
        syncPlayNewName = "Nom du nouveau salon"
        syncPlayCreate = "Créer un salon"
        syncPlayRooms = "Salons SyncPlay Jellyfin actifs"
        syncPlayNoRooms = "Aucun salon actif. Créez-en un ci-dessus et lancez la lecture !"
        syncPlayParticipants = "Participants : %1\$d • %2\$s"
        syncPlayJoin = "Rejoindre"
        syncPlayStarted = "Salon SyncPlay créé : %s"
        syncPlayUnavailable = "SyncPlay indisponible : %s"
        syncPlayCheckJellyfin = "Vérifiez Jellyfin"
        syncPlayJoined = "SyncPlay rejoint : %s"
        syncPlayRoomFallback = "Salon"
        syncPlayJoinFailed = "Impossible de rejoindre SyncPlay : %s"
        syncPlayLeft = "Salon SyncPlay quitté"
        syncPlayLeaveFailed = "Impossible de quitter SyncPlay : %s"
        syncPlayGroupFallback = "Séance partagée"
        syncPlayNoticeLeft = "Vous avez quitté la séance partagée"
        syncPlayNoticeAccessDenied = "Quelqu'un du groupe n'a pas accès à ce titre"
        syncPlayNoticeUserJoined = "%s a rejoint la séance"
        syncPlayNoticeUserLeft = "%s a quitté la séance"
        syncPlayNoticeWaiting = "En attente que tout le monde soit prêt..."
        syncPlayStatePlaying = "Lecture"
        syncPlayStatePaused = "En pause"
        syncPlayStateIdle = "Inactif"
        syncPlayStateWaiting = "En attente"

        // App update dialog (0.8)
        updateAvailable = "Lumen %s disponible"
        updateReleaseLink = "Version GitHub : %s"
        updateDownloadAndInstall = "Télécharger et installer"
        updateInstallNow = "Installer la mise à jour"
        updateAllowPermission = "Autoriser et installer"
        updateRetry = "Réessayer le téléchargement"
        updateDownloading = "Téléchargement de la mise à jour…"
        updateDownloadingPercent = "Téléchargement… %1\$d%% (%2\$s / %3\$s)"
        updatePermissionHint = "Activez « Installer des applis inconnues » pour Lumen dans les paramètres TV, puis revenez ici."
        updateReadyHint = "Mise à jour téléchargée. Appuyez sur Installer si l'installeur ne s'est pas ouvert."
        updateFailedPrefix = "Échec de la mise à jour : %s"
        updateDownloadFailed = "Échec du téléchargement"
        updateInstallerUnavailable = "Impossible d'ouvrir le programme d'installation d'Android."
        updateAutoToggleLabel = "Mise à jour auto à l'ouverture"
        updateAutoToggleDesc = "Télécharge automatiquement les nouvelles versions au démarrage et propose l'installation"
        updateLater = "Plus tard"
        settingsUpdatesSection = "Mises à jour"
        settingsAutoUpdateTitle = "Mise à jour automatique"
        settingsAutoUpdateDesc = "Télécharge automatiquement les nouvelles versions à l'ouverture de Lumen et propose l'installation"
        settingsCheckUpdatesTitle = "Rechercher des mises à jour"
        settingsCheckUpdatesDesc = "Version actuelle : %s · Appuyez sur OK pour vérifier"
        settingsCheckingUpdates = "Recherche de mises à jour…"
        settingsUpdateUpToDate = "Vous utilisez la dernière version (%s)"
        settingsUpdateFound = "Lumen %s est disponible · Appuyez sur OK pour mettre à jour"
        settingsUpdateCheckFailed = "Impossible de vérifier les mises à jour maintenant"

        // Player (0.8)
        playerSubtitleSyncHud = "Synchro des sous-titres : %s"
        playerSkippedRecapUndo = "Résumé passé • Annuler"
        playerSkippedIntroUndo = "Générique passé • Annuler"
        playerSkipRecap = "Passer le résumé"
        playerSkipIntro = "Passer le générique"
        playerNextEpisode = "Épisode suivant"
        playerPause = "Pause"
        playerBack10 = "Reculer de 10 s"
        playerForward10 = "Avancer de 10 s"
        playerEpisodes = "Épisodes"
        playerAudioSubtitles = "Audio et sous-titres"
        playerCaptions = "Sous-titres"
        playerAudio = "Audio"
        playerChapters = "Chapitres"
        playerCaptionStyle = "Style des sous-titres"
        playerNoSubtitles = "Aucune piste de sous-titres dans ce flux"
        playerNoAudioTracks = "Piste audio par défaut"
        playerPlaybackSettings = "Paramètres de lecture"
        playerVideoStream = "Flux vidéo"
        playerAudioInfo = "Audio : %s"
        playerQualityInfo = "Qualité : %1\$s • %2\$s"
        playerNextIn = "Épisode suivant dans %d s"
        playerUpNext = "À suivre"
        playerPlayNow = "Lire maintenant"
        playerWatchCredits = "Voir le générique"
        playerLive = "DIRECT"
        playerSeekPreview = "Aperçu de la position"
        playerSelectEpisode = "Choisissez un épisode à lire"
        playerNotOnJellyfin = "Indisponible sur Jellyfin"
        playerNowPlaying = "En cours de lecture"
        playerChaptersCount = "Chapitres (%d)"
        playerAudioTracks = "Pistes audio"
        playerAudioTrackN = "Audio %d"
        playerSubtitleTrackN = "Sous-titre %d"
        playerRemoteSubtitleFallback = "Sous-titre %s"
        playerChapterN = "Chapitre %d"
        playerTrailerResolveFailed = "Impossible de récupérer la bande-annonce"
        playerInvalidItem = "Identifiant de média non valide"
        playerNoProfile = "Aucun profil Jellyfin actif"
        playerInitFailed = "Impossible de démarrer la lecture"
        playerTranscodeFallback = "Lecture directe non prise en charge — passage au transcodage HLS (%s)"
        playerStreamError = "Erreur de lecture du flux"
        playerPlaybackError = "Erreur de lecture : %s"
        playerErrorSignInAgain = "Reconnectez-vous au serveur qui contient ce titre pour le lire"
        playerErrorNoEpisodes = "Aucun épisode lisible trouvé pour %s"
        playerErrorNoSources = "Jellyfin n'a renvoyé aucune source lisible"
        playerErrorNotSignedIn = "Vous n'êtes pas connecté à ce serveur"
        playerNoRemoteSubtitles = "Aucun sous-titre en ligne trouvé pour %s"
        playerSubtitleSearchFailed = "Échec de la recherche de sous-titres : %s"
        playerSubtitleDownloaded = "Sous-titre téléchargé — rechargement de la piste…"
        playerSubtitleDownloadFailed = "Échec du téléchargement : %s"
        playerSubtitleDownloads = "%d téléchargements"
        playerChannelBanner = "CH %1\$s · %2\$s"
        playerOpenWithExternal = "Ouvrir avec un lecteur externe"
        playerAssEngine = "Moteur de sous-titres ASS / SSA"
        playerAssTrackN = "Piste ASS n° %s"
        playerSubtitleSync = "Synchro des sous-titres (%s)"
        playerSubtitleSyncBitmap = "Sous-titres texte uniquement — les pistes image (PGS/VobSub) ne peuvent pas être décalées."
        playerSearchSubtitles = "Rechercher / télécharger des sous-titres"
        playerSearching = "Recherche…"
        playerSpeed = "Vitesse de lecture"
        playerVideoQuality = "Qualité vidéo"
        playerAudioRouting = "Home cinéma et sortie audio"
        playerPassthrough = "Audio passthrough (HDMI / Atmos / DTS)"
        playerDownmix = "Mixage stéréo 2.0 (nuit / barre de son)"
        playerAutomation = "Automatisation et affichage"
        playerSubtitleSize = "Taille des sous-titres"
        playerSubtitleBackground = "Fond des sous-titres"
        playerStreamInfo = "Infos sur le flux"
        qualityAuto = "Auto (lecture directe)"
        assStyled = "Stylisé (ASS)"
        assBurnIn = "Incrusté par le serveur"
        assPlain = "Texte brut"

        // Profiles (0.8)
        profileDone = "Terminé"
        profileManage = "Gérer les profils"
        profileWhoIsWatching = "Qui regarde ?"
        profileSignInPassword = "Se connecter avec un mot de passe"
        profileQuickConnect = "Connexion rapide"
        profileQuickConnectHint = "Ouvrez Jellyfin ou Seerr sur votre téléphone ou ordinateur → Connexion rapide, puis saisissez ce code :"
        profileWaitingApproval = "En attente d'approbation…"
        profileDetectedAccounts = "Comptes Jellyfin détectés :"
        profileUsername = "Nom d'utilisateur Jellyfin"
        profilePassword = "Mot de passe"
        profileSigningIn = "Connexion..."
        profileSignIn = "Se connecter"
        profileUseQuickConnect = "Connexion rapide"
        profileUsePassword = "Mot de passe"
        profileEnterPin = "Saisissez le code PIN de %s"
        profileSettingsTitle = "Paramètres du profil • %s"
        profileTabAppearance = "Apparence et langue"
        profileTabTheater = "Home cinéma"
        profileTabKids = "Enfants et PIN"
        profileUiPreset = "Style d'interface"
        profileAppLanguage = "Langue de l'appli"
        profileMetadataLanguage = "Langue des métadonnées / Seerr"
        profileAutoplayPreviews = "Lecture auto des aperçus pendant la navigation"
        profilePassthrough = "Audio passthrough HDMI (TrueHD / DTS-HD / EAC3)"
        profileDownmix = "Mixage stéréo (haut-parleurs TV / mode nuit)"
        profileAssSubtitles = "Sous-titres anime ASS / SSA"
        profilePreferredLanguage = "Langue audio / sous-titres préférée"
        profileAudioChip = "Audio : %s"
        profileSubtitleChip = "ST : %s"
        profileKidsMode = "Profil enfant (contrôle parental)"
        profileAllowKidsRequests = "Autoriser les demandes Seerr en mode enfant"
        profileMaxRating = "Classification maximale autorisée"
        ratingAll = "Tous âges (sans restriction)"
        ratingTeen = "Ados (PG-13 / TV-14)"
        ratingFamily = "Famille (PG / TV-PG)"
        ratingKids = "Enfants uniquement (G / TV-Y)"
        profilePinLocked = "Code PIN du profil (verrouillé)"
        profileSetPin = "Définir un code PIN à 4 chiffres"
        profilePinNewPlaceholder = "•••• (nouveau code à 4 chiffres)"
        profilePinPlaceholder = "4 chiffres (facultatif)"
        profileRemovePin = "Retirer le PIN"
        profilePinInvalid = "Le code PIN doit comporter exactement 4 chiffres."
        profileConfirmDelete = "Confirmer"
        profileDelete = "Supprimer le profil"
        profileEdit = "Modifier le profil"
        profilePinProtected = "Protégé par PIN"
        profileAdd = "Ajouter un profil"
        profilePinIncorrect = "Code PIN incorrect. Réessayez."
        profilePinLockedOut = "Trop de tentatives incorrectes. Réessayez dans %d s."
        profileInvalidCredentials = "Nom d'utilisateur ou mot de passe Jellyfin incorrect."
        profileSignInForbidden = "Connexion refusée (HTTP 403). Vérifiez les autorisations du compte."
        profileSignInFailed = "Échec de la connexion"
        profileQuickConnectDisabled = "La connexion rapide n'est pas activée sur ce serveur — connectez-vous avec votre mot de passe ci-dessous."
        profileQuickConnectExpired = "Le code de connexion rapide a expiré ou le serveur ne répond plus — connectez-vous avec votre mot de passe, ou revenez à la connexion rapide pour obtenir un nouveau code."

        // UI presets (0.8)
        presetPickerTitle = "Apparence et style"
        presetPickerSubtitle = "Personnalisez la disposition et l'apparence pour %s"
        presetNetflixDesc = "Onglets en haut • Grande affiche • Chiffres du Top 10 • Accent pourpre"
        presetAppleTvDesc = "Barre en verre flottante • Grande bannière plein écran • Vignettes 16:9"
        presetDisneyDesc = "Barre d'en-tête • Fond bleu nuit • Halo bleu électrique"

        // Requests screen (0.8)
        requestsTitle = "Demandes et téléchargements"
        requestsSubtitle = "Suivez vos films et séries demandés • Mise à jour automatique"
        requestsSubtitleJellyfinOnly = "Les demandes ne sont pas configurées • Connectez un serveur dans Paramètres"
        requestsSeerrNotConnected = "Demandes non configurées"
        requestsSeerrNotConnectedHint = "Demandez à votre administrateur de connecter Seerr dans les paramètres du serveur."
        requestsEmpty = "Aucune demande pour l'instant — recherchez un film ou une série pour le demander."
        requestsRequestedBy = "Demandé par %1\$s • %2\$s"
        requestsFilterAvailable = "Prêts"
        requestsLoadFailed = "Impossible de charger les demandes"
        requestsApproved = "Approuvé « %s »"
        requestsDeclined = "Refusé « %s »"
        requestsApproveFailed = "Échec de l'approbation"
        requestsDeclineFailed = "Échec du refus"

        // Search screen (0.8)
        searchVoicePrompt = "Recherchez des films, séries ou acteurs"
        searchPlaceholderSeerr = "Rechercher des films, séries ou acteurs..."
        searchPlaceholderLibrary = "Rechercher des films, séries ou acteurs..."
        searchVoice = "Recherche vocale"
        searchFilmography = "Filmographie • %s"
        searchGenreHeader = "Genre • %s"
        searchClear = "Effacer"
        searchTopSearches = "Recherches populaires"
        searchTypeHint = "Saisissez le nom d'un film, d'une série ou d'un acteur."
        searchNoMatches = "Aucun titre correspondant."
        searchNoResults = "Aucun résultat pour « %s »"
        searchPeople = "Personnes"
        searchFilmographyFallback = "Filmographie"

        // Setup screen (0.8)
        setupTitle = "Configuration du serveur"
        setupUpdateReady = "Mise à jour %s prête"
        setupIntro = "Ajoutez votre serveur Jellyfin (et, en option, un serveur de demandes Seerr v3+). Hors de chez vous, les URL du réseau local basculent automatiquement vers les URL distantes."
        setupJellyfinUrl = "URL du serveur Jellyfin (principale / distante)"
        setupJellyfinUrlPlaceholder = "https://jellyfin.example.com ou http://192.168.1.100:8096"
        setupJellyfinLocalUrl = "URL locale Jellyfin sur le LAN (facultatif, secours)"
        setupJellyfinOnlyDesc = "Ignorer Seerr/Jellyseerr et parcourir directement votre bibliothèque Jellyfin"
        setupSeerrUrl = "URL Seerr v3+ / Jellyseerr (principale / distante)"
        setupSeerrLocalUrl = "URL locale Seerr sur le LAN (facultatif, secours)"
        setupSeerrApiKey = "Clé API Seerr (facultatif — dans les paramètres Seerr)"
        setupSeerrApiKeyPlaceholder = "Laissez vide pour vous connecter automatiquement avec votre compte Jellyfin"
        setupSelfSigned = "Faire confiance aux certificats HTTPS auto-signés"
        setupSelfSignedDesc = "Utile pour les proxys inverses de homelab avec une autorité de certification locale"
        setupConnect = "Connecter et continuer"
        setupDiscovery = "Détection automatique sur le réseau"
        setupDiscoveryScanning = "Recherche de serveurs Jellyfin via UDP 7359…"
        setupDiscoveryNone = "Aucun serveur détecté pour l'instant. Appuyez sur Rechercher pour analyser votre réseau."
        setupCompanion = "Configuration depuis le téléphone"
        setupCompanionHint = "Pas envie de saisir des URL à la télécommande ? Scannez avec votre téléphone sur le même Wi-Fi pour les coller directement :"
        setupCompanionQr = "QR code de configuration"
        setupCompanionOffline = "Connectez le téléviseur au Wi-Fi ou à l'Ethernet pour le configurer depuis votre téléphone."
        setupScanNetwork = "Analyser le réseau"
        setupScanning = "Recherche…"
        setupScan = "Rechercher"
        setupCompanionReceived = "Paramètres reçus depuis le téléphone ! Prêt à se connecter."
        setupJellyfinOnlyEnabled = "Mode Jellyfin uniquement activé (demandes Seerr facultatives)"
        setupFoundServers = "Serveurs Jellyfin trouvés sur votre réseau : %d"
        setupSelectedServer = "Sélectionné : %1\$s (%2\$s)"
        setupNeedJellyfinUrl = "Saisissez une URL Jellyfin ou choisissez un serveur détecté."
        setupNeedSeerrUrl = "Saisissez une URL Seerr ou activez le mode Jellyfin uniquement."
        setupTesting = "Test des connexions aux serveurs..."
        setupConnected = "Connecté à %1\$s (%2\$s)"
        setupConnectionFailed = "Échec de la connexion : %s"
        setupCheckUrls = "Vérifiez les URL et le réseau"

        // Hero banner & cards (0.8)
        heroFilm = "FILM"
        heroTop10RankMovies = "N° %d des films aujourd'hui"
        heroTop10RankShows = "N° %d des séries aujourd'hui"
        heroSeries = "SÉRIE"
        heroFeaturedFilm = "FILM À LA UNE"
        heroFeaturedSeries = "SÉRIE À LA UNE"
        heroViewProgress = "Voir la progression"
        heroTogglePreviewAudio = "Activer ou couper le son de l'aperçu"
        cardDownloading = "Téléchargement..."
        cardPartial = "Partiel"
        cardBadgePlay = "LIRE"
        cardBadgeRequest = "+ DEM"
        cardCollection = "COLLECTION"
        cardTopRank = "TOP %d"
        cardHoldOk = "Maintenir OK"
        profileMenuSwitchProfile = "Changer de profil"
        homeFilterAllTitles = "Tous les titres"
        cardTimeLeft = "%s restantes"
        librarySortFilter = "Trier et filtrer"
        librarySortBy = "Trier par"
        libraryShow = "Afficher"
        detailsMore = "Plus"
        detailsTabEpisodes = "Épisodes"
        detailsTabCollection = "Collection"
        profileParentPinName = "un profil parent"
        serversSection = "Autres serveurs"
        serversAddTitle = "Ajouter un autre serveur"
        serversAddDesc = "Intégrez la bibliothèque Jellyfin d'un ami à l'accueil, à la recherche et à vos bibliothèques. Les demandes, la TV en direct et Regarder Ensemble restent sur votre propre serveur."
        serverStatusOnline = "Connecté en tant que %s"
        serverStatusOffline = "Ce serveur est injoignable pour le moment. Ses titres sont masqués jusqu'à son retour."
        serverStatusAuth = "Ce serveur vous a déconnecté. Sélectionnez-le pour vous reconnecter."
        serverStatusNotSignedIn = "Ce profil n'est pas connecté ici. Sélectionnez-le pour vous connecter."
        serverBitrateTitle = "Limite de qualité de streaming pour %s"
        serverBitrateNoLimit = "Aucune limite"
        serverRemove = "Retirer %s"
        serverRemoveDesc = "Ses titres disparaissent de ce téléviseur pour tous les profils. Rien n'est supprimé sur le serveur."
        serverRemoveConfirm = "Sélectionnez à nouveau pour retirer %s"
        serverSignIn = "Se connecter"
        serverSignInAgain = "Se reconnecter"
        serverReSignInTitle = "Se reconnecter à %s"
        serverReSignInBody = "Ce serveur n'accepte plus la connexion enregistrée (le mot de passe a peut-être changé). Ses titres sont masqués jusqu'à ce que vous vous reconnectiez. Tout le reste continue de fonctionner."
        serverReSignInLater = "Plus tard"
        addServerIntro = "Saisissez l'adresse de l'autre serveur Jellyfin. S'il est sur ce réseau, choisissez-le dans la liste. Vous vous connecterez à l'étape suivante."
        addServerAddress = "Adresse du serveur"
        addServerLocalAddress = "Adresse sur ce réseau (facultatif)"
        addServerTrustSelfSigned = "Faire confiance au certificat auto-signé de ce serveur"
        addServerContinue = "Continuer"
        addServerChecking = "Vérification..."
        addServerPhoneHint = "Ou saisissez l'adresse sur votre téléphone : scannez le code en étant sur le même Wi-Fi."
        addServerSignInTitle = "Se connecter à %s"
        addServerSignInHint = "Le nom d'utilisateur de ce profil est déjà rempli. Saisissez le mot de passe de votre compte sur ce serveur. Seul le jeton de connexion est conservé, jamais le mot de passe."
        addServerUsername = "Nom d'utilisateur"
        addServerPassword = "Mot de passe"
        addServerSigningIn = "Connexion..."
        addServerUseQuickConnect = "Utiliser la connexion rapide"
        addServerUsePassword = "Utiliser plutôt un mot de passe"
        addServerQuickConnectHint = "Sur un appareil déjà connecté à %s, ouvrez Connexion rapide et saisissez ce code :"
        addServerQuickConnectWaiting = "En attente d'approbation..."
        addServerSyncing = "Connecté. Ajout de la bibliothèque de %s..."
        addServerErrorUsername = "Saisissez un nom d'utilisateur."
        addServerErrorCredentials = "Impossible de se connecter en tant que %s. Vérifiez le mot de passe, essayez un autre nom d'utilisateur ou utilisez la connexion rapide."
        addServerErrorQuickConnect = "La connexion rapide n'est pas disponible sur ce serveur. Connectez-vous plutôt avec un mot de passe."
        addServerErrorQuickConnectExpired = "Le code de connexion rapide n'a pas été approuvé à temps. Réessayez ou utilisez un mot de passe."
        homeServerOffline = "%s est hors ligne. Le reste du contenu est affiché."
        homeServerNeedsSignIn = "%s nécessite une nouvelle connexion (Paramètres > Autres serveurs)."
        homeNothingForProfileHint = "Rien ici n'est classé pour ce profil. Les titres sans classification sont masqués sur les profils Enfants ou limités."
        playerBurnInBadge = "Incrusté"
        playerForcedBadge = "Forcé"
        playerBitmapBurnInSection = "Sous-titres image (Incrustation serveur)"
        playerAudioSync = "Synchro audio (%s)"
        playerAudioSyncHud = "Synchro audio : %s"
        playerAudioSyncHint = "S'applique à l'audio PCM décodé (ignoré en passthrough HDMI)."
        playerAspectRatio = "Format d'image / Zoom"
        resizeModeFit = "Ajuster"
        resizeModeFill = "Remplir / Rogner"
        resizeModeStretch = "Étirer"
        playerSleepTimer = "Minuterie de veille"
        sleepTimerEndOfVideo = "Fin de la vidéo"
        sleepTimerHudSet = "Minuterie activée : %s"
        sleepTimerHudCancelled = "Minuterie annulée"
        sleepTimerHudTriggered = "Minuterie atteinte — lecture mise en pause"
        sleepTimerMinutesShort = "%d min"
        playerStillWatchingTitle = "Vous regardez toujours ?"
        playerStillWatchingBody = "À suivre : %s"
        playerStillWatchingContinue = "Continuer à regarder"
        playerStillWatchingExit = "Quitter le lecteur"
        statsPlayMethod = "Méthode : %s"
        statsPlayMethodDirectPlay = "Lecture directe"
        statsPlayMethodDirectStream = "Flux direct / Remux"
        statsPlayMethodTranscode = "Transcodage"
        statsTranscodeReasons = "Raison : %s"
        statsVideoLine = "Vidéo : %s"
        statsAudioLine = "Audio : %s"
        statsDecoderLine = "Décodeur : %s"
        statsBufferDroppedLine = "Tampon : %.1fs • Perdues : %d"
        settingsSoftwareAudioTitle = "Décodage audio logiciel"
        settingsSoftwareAudioDesc = "Décode AC3, E-AC3, DTS et TrueHD localement en PCM via FFmpeg pour lire la vidéo directement sans passthrough HDMI."
        settingsSubtitleModeTitle = "Mode de sous-titres"
        subtitleModeDefault = "Par défaut"
        subtitleModeSmart = "Intelligent"
        subtitleModeOnlyForced = "Forcés uniquement"
        subtitleModeAlways = "Toujours"
        subtitleModeNone = "Aucun"
        settingsBingeLimitTitle = "Alerte « Vous regardez toujours ? »"
        settingsBingeLimitDesc = "Met en pause après ce nombre d'épisodes lancés automatiquement."
        settingsBingeEpisodes = "%d épisodes"
        settingsHomeBitrateTitle = "Limite de débit du serveur principal"
        // Phase 2
        rowNextUp = "À suivre"
        rowContinueWatching = "Reprendre la lecture"
        rowReadyToWatch = "Prêt à regarder • Vos rappels"
        rowGemsForYou = "Pépites pour vous"
        rowTodaysTopPicks = "Notre sélection du jour pour vous"
        rowAwardWinningTv = "Séries primées"
        rowTop10TvToday = "Top 10 des séries aujourd'hui"
        rowTop10MoviesToday = "Top 10 des films aujourd'hui"
        rowTop10TvIn = "Top 10 des séries aujourd'hui · %s"
        rowTop10MoviesIn = "Top 10 des films aujourd'hui · %s"
        rowBecauseYouWatched = "Parce que vous avez regardé %s"
        rowBecauseYouWatchedGeneric = "Parce que vous avez regardé"
        rowSeasonalPicksGeneric = "Sélection de saison"
        rowSeasonalRomance = "Soirée en amoureux & romance"
        rowSeasonalSummer = "Blockbusters de l'été"
        rowSeasonalSpooky = "Frissons de saison"
        rowSeasonalAutumn = "Douceurs d'automne & Thanksgiving"
        rowSeasonalHoliday = "Favoris des fêtes"
        rowSeasonalChristmas = "Noël et favoris des fêtes"
        rowSeasonalHolidayRomCom = "Comédies et romances de Noël"
        rowSeasonalHolidayFamily = "Classiques de Noël en famille"
        rowSeasonalNewYears = "Pour fêter le Nouvel An"
        rowSeasonalFreshStarts = "Nouveaux départs et feel-good"
        rowSeasonalWinter = "Soirées d'hiver et frissons enneigés"
        rowSeasonalAwards = "Spécial saison des récompenses"
        rowSeasonalValentines = "Saint-Valentin et soirée en amoureux"
        rowSeasonalRomComs = "Comédies romantiques incontournables"
        rowSeasonalStPatricks = "Saint-Patrick et favoris irlandais"
        rowSeasonalEaster = "Pâques et favoris du printemps"
        rowSeasonalSpring = "Sélection feel-good de printemps"
        rowSeasonalMothersDay = "Fête des Mères et histoires émouvantes"
        rowSeasonalFathersDay = "Favoris de la Fête des Pères"
        rowSeasonalSummerEscapes = "Road trips et escapades d'été"
        rowSeasonalEarlyAutumn = "Rentrée et douceur d'automne"
        rowSeasonalSpookyThrillers = "Classiques d'épouvante et thrillers"
        rowSeasonalSpookyFamily = "Frissons amusants en famille"
        rowSeasonalFamilyComedies = "Comédies familiales chaleureuses"
        rowSeasonalAcclaimed = "Films salués par la critique"
        rowNewOnDigital = "Nouveautés en numérique et streaming"
        rowRecentlyAdded = "Ajouts récents"
        rowNeedALaugh = "Besoin de rire ?"
        rowAnimationCriticsLove = "L'animation saluée par la critique"
        rowBlockbusterMovies = "Films à grand spectacle"
        rowMovieComedies = "Comédies"
        rowMovieActionAdventure = "Films d'action et d'aventure"
        rowMovieHorror = "Films d'horreur"
        rowMovieDrama = "Films dramatiques"
        rowMovieFamilyAnimation = "Animation en famille"
        rowMovieSciFi = "Films de science-fiction"
        rowAwardWinningTvDramas = "Séries dramatiques primées"
        rowThirtyMinuteHits = "Pressé ? Essayez ces succès de 30 minutes"
        rowImaginativeTv = "Séries pleines d'imagination"
        rowFamiliarTvFavorites = "Séries préférées de toujours"
        rowTvComedies = "Séries comiques"
        rowNewOnLumen = "Nouveautés sur Lumen"
        rowTvCrime = "Séries policières"
        rowAiringThisWeek = "Nouveaux épisodes cette semaine"
        rowComingToStreamingDvd = "Bientôt en streaming et en DVD"
        rowComingSoonTv = "Bientôt • Séries"
        rowWatchItAgain = "À revoir"
        rowLibraryMovies = "Films de votre bibliothèque"
        rowLibraryShows = "Séries de votre bibliothèque"
        rowGenreInLibrary = "Dans votre bibliothèque • %s"
        rowGenreTop10Movies = "Top 10 des films · %s"
        rowGenreMoreMovies = "Plus de films · %s"
        rowGenreTop10Tv = "Top 10 des séries · %s"
        rowGenreMoreTv = "Plus de séries · %s"
        rowTop10OnService = "Top 10 sur %s"
        rowTrendingNow = "Tendances du moment"
        rowJustAddedToServer = "Ajouté récemment à votre serveur"
        rowSavedShows = "Séries enregistrées"
        rowSavedMovies = "Films enregistrés"
        cardUpNext = "À suivre"
        settingsMergeNextUpTitle = "Fusionner À suivre dans Reprendre"
        settingsMergeNextUpDesc = "Afficher les prochains épisodes avec les titres en cours au lieu d'une ligne À suivre séparée."
        actionLibraries = "Bibliothèques"
        librariesDialogTitle = "Vos bibliothèques"
        librariesEmpty = "Aucune bibliothèque vidéo trouvée."
        libraryFolderView = "Vue dossiers"
        libraryGridView = "Tous les titres"
        libraryFolderBadge = "DOSSIER"
        playlistsSectionTitle = "Playlists"
        playlistsEmpty = "Aucune playlist pour le moment."
        playlistItemCount = "%d éléments"
        playlistCreateNew = "Créer une playlist"
        playlistNameHint = "Nom de la playlist"
        playlistAddedFeedback = "Ajouté à %s"
        playlistCreatedFeedback = "Playlist créée : %s"
        playlistRemovedFeedback = "Retiré de la playlist"
        actionAddToPlaylist = "Ajouter à une playlist"
        actionRemoveFromPlaylist = "Retirer de la playlist"
        actionPlayAll = "Tout lire"
        actionShuffle = "Aléatoire"
        playerQueuePosition = "File %s"
        playerPreviousTrack = "Précédent"
        actionPlayFromBeginning = "Lire depuis le début"
        actionMarkSeasonWatched = "Marquer la saison comme vue"
        actionMarkSeasonUnwatched = "Marquer la saison comme non vue"
        actionMediaInfo = "Infos média"
        mediaInfoDialogTitle = "Infos média"
        mediaInfoFile = "Fichier"
        mediaInfoContainer = "Conteneur"
        mediaInfoSize = "Taille"
        mediaInfoBitrate = "Débit"
        mediaInfoStreams = "Pistes"
        mediaInfoStreamVideo = "Vidéo"
        mediaInfoStreamAudio = "Audio"
        mediaInfoStreamSubtitle = "Sous-titres"
        episodeCodeTitle = "S%1\$d E%2\$d · %3\$s"
        actionTrackPicker = "Audio et sous-titres"
        trackPickerTitle = "Choisir l'audio et les sous-titres"
        trackPickerPlayWithSelection = "Lire avec les pistes choisies"
        actionDeleteItem = "Supprimer du serveur"
        deleteConfirmTitle = "Supprimer « %s » ?"
        deleteConfirmBody = "Cette action supprime définitivement le fichier média de votre serveur Jellyfin. Elle est irréversible."
        deleteConfirmStep1 = "Oui, je veux supprimer ceci"
        deleteConfirmStep2 = "Confirmer la suppression définitive"
        deleteSuccessFeedback = "Supprimé du serveur"
        deleteFailed = "Impossible de supprimer l'élément"
        playlistAddFailed = "Impossible d'ajouter à la playlist"
        playlistCreateFailed = "Impossible de créer la playlist"
        playlistWrongServer = "Ce titre n'est pas sur le serveur qui contient vos playlists."
        liveViewList = "Liste"
        liveViewGrid = "Grille EPG"
        liveFilterAll = "Tous"
        liveFilterFavorites = "Favoris"
        liveFilterMovies = "Films"
        liveFilterSports = "Sports"
        liveFilterNews = "Actualités"
        liveFilterKids = "Enfants"
        liveFilterEmpty = "Aucune chaîne ne correspond à ce filtre"
        liveFavoriteAdd = "Ajouter aux favoris"
        liveFavoriteRemove = "Retirer des favoris"
        liveGridEarlier = "Plus tôt"
        liveGridNow = "Maintenant"
        liveGridLater = "Plus tard"
        liveNoProgramData = "Aucune donnée de guide"
        dvrPrePadding = "Commencer plus tôt"
        dvrPostPadding = "Terminer plus tard"
        dvrPaddingMinutes = "%d min"
        dvrRecordNewOnly = "Nouveaux épisodes uniquement"
        dvrRecordAnyChannel = "Enregistrer sur n'importe quelle chaîne"
        playerChannels = "Chaînes"
        playerChannelsTitle = "Chaînes en direct"
        playerCinemaIntroBadge = "Intro cinéma"
        playerSkipCinemaIntro = "Passer l'intro"
        settingsLivingRoomSection = "Salon"
        settingsScreensaverTitle = "Écran de veille OLED"
        settingsScreensaverMinutes = "%d min"
        settingsCinemaIntrosTitle = "Intros cinéma"
        settingsCinemaIntrosDesc = "Lit les intros Jellyfin avant de démarrer un film depuis le début."
        settingsThemeSongsTitle = "Thèmes musicaux"
        settingsThemeSongsDesc = "Joue doucement la musique du thème sur les pages de détails."
        screensaverWakeHint = "Appuyez sur une touche pour réveiller"
        playerSkipCredits = "Passer le générique de fin"
        playerSkipCommercial = "Passer la pub"
        playerSkipPreview = "Passer l'aperçu"
        playerSkippedCommercialUndo = "Pub passée • Annuler"
        playerSkippedPreviewUndo = "Aperçu passé • Annuler"
        playerNightMode = "Mode nuit · Dialogues renforcés"
        playerNightModeHint = "Équilibre les scènes fortes et les dialogues faibles. Le Dolby et le DTS envoyés à un ampli en passthrough ne sont pas modifiés."
        searchRecent = "Recherches récentes"
        searchClearRecent = "Effacer"
        playerYoureWatching = "Vous regardez"
        playerPausedLabel = "En pause"
        playerMoreLikeThis = "Titres similaires"
        actionRateLike = "J'aime"
        actionRateDislike = "Pas pour moi"
        actionRateLiked = "Aimé · Annuler"
        actionRateDisliked = "Pas pour moi · Annuler"
        detailsRatingSaved = "Merci, nous en tiendrons compte pour vos suggestions."
        detailsRatingCleared = "Note supprimée."
        detailsRatingFailed = "Impossible d'enregistrer la note : %s"
        settingsAutoSkipCommercialsTitle = "Passer pubs et aperçus automatiquement"
        settingsAccessibilitySection = "Accessibilité"
        settingsAudioDescriptionTitle = "Préférer l'audiodescription"
        settingsAudioDescriptionDesc = "Lit la piste audiodécrite dans votre langue quand le titre en a une."
        settingsTextSizeTitle = "Taille du texte"
        settingsReduceMotionTitle = "Réduire les animations"
        settingsReduceMotionDesc = "Pas de zoom sur les cartes et boutons sélectionnés, ni de bandes-annonces animées sur l'accueil."
        settingsHighContrastTitle = "Sélection à contraste élevé"
        settingsHighContrastDesc = "Un contour jaune vif plus épais autour de l'élément sélectionné."
        playerAutoSkipCommercials = "Passer pubs et aperçus"
        playerReplayWithSubtitles = "Revoir 10 s avec sous-titres"
        errorHttpAuthRequired = "Authentification requise (HTTP %d) : reconnectez votre profil ou ajoutez une clé API Seerr dans les paramètres du serveur"
        errorHttpNotFound = "Élément introuvable sur le serveur (HTTP %d)"
        errorHttpAlreadyRequested = "Ce titre a déjà été demandé (HTTP %d)"
        errorHttpServer = "Erreur du serveur (HTTP %d) : vérifiez que Jellyfin et Seerr fonctionnent correctement"
        // 0.9.8
        rowTraktRecommended = "Recommandé pour vous sur Trakt"
        settingsTraktTitle = "Connecter Trakt"
        settingsTraktDesc = "Ajoute vos recommandations Trakt personnelles à l'accueil de ce profil."
        settingsTraktConnected = "Connecté. Appuyez pour déconnecter."
        settingsTraktCode = "Sur votre téléphone, allez sur %1\$s et saisissez %2\$s. Appuyez pour annuler."
        settingsTraktExpired = "Le code a expiré. Appuyez pour réessayer."
        settingsTraktDenied = "La connexion a été refusée."
        settingsTraktFailed = "Connexion impossible : %s"
        rowTopPicksFor = "Notre sélection pour %s"
        rowBecauseYouLiked = "Parce que vous avez aimé %s"
        rowUnwatchedInLibrary = "Pas encore vus dans votre bibliothèque"
        rowHiddenGems = "Pépites cachées sur votre serveur"
        rowForgottenInLibrary = "Ajouté il y a un moment, jamais commencé"
        rowShortTonight = "Peu de temps ? Films de moins de 100 minutes"
        rowPopularHousehold = "Populaire chez vous"
        rowDirectedBy = "Réalisé par %s"
        rowStarring = "Avec %s"
        rateTitle = "Noter"
        rateNotForMe = "Pas pour moi"
        rateLike = "J'aime"
        rateLove = "J'adore !"
        rateClear = "Retirer la note"
        actionNotInterested = "Pas intéressé"
        rateSavedLike = "Merci ! Vous verrez plus de titres comme %s."
        rateSavedLove = "Adoré ! %s guidera votre sélection."
        rateSavedDislike = "Compris. Vous verrez moins de titres comme %s."
        rateCleared = "Note retirée"
        rateFailed = "Impossible d'enregistrer : %s"
        notInterestedFeedback = "%s ne sera plus recommandé"
        settingsRecommendationsSection = "Recommandations"
        settingsPersonalRowOrderTitle = "Trier les rangées de l'accueil selon ce que je regarde"
        settingsPersonalRowOrderDesc = "Les rangées que vous utilisez remontent. Désactivé si vous définissez un ordre dans Personnaliser l'accueil."
        settingsResetTasteTitle = "Réinitialiser les recommandations"
        settingsResetTasteDesc = "Oublie les notes, les titres « Pas intéressé » et l'historique des rangées de ce profil."
        settingsResetTasteConfirm = "Appuyez à nouveau pour réinitialiser."
        settingsResetTasteDone = "Recommandations réinitialisées."
        upcomingDateWithYearPattern = "d MMM yyyy"
        statusNotReleasedYet = "Pas encore sorti"
        statusNotReleasedWithDate = "Pas encore sorti · %s"
        statusReleasesDate = "Sortie : %s"
        statusInTheaters = "Au cinéma · Pas encore en streaming"
        statusInTheatersWithDate = "Au cinéma · En streaming %s"
        statusSearchingForDownload = "Recherche du téléchargement…"
        statusWaitingForApproval = "En attente d'approbation"
        statusWaitingApprovalWithDate = "En attente d'approbation · Sortie %s"
        statusReadyToWatch = "Prêt à regarder"
        statusReadyToWatch4k = "Prêt à regarder (4K)"
        statusSomeEpisodesReady = "Certains épisodes prêts"
        statusPartiallyReady = "Partiellement prêt"
        statusDeclined = "Refusé"
        statusAirsDate = "Diffusion %s"
        statusComingSoon = "Bientôt disponible"
        statusRequestedWaitingRelease = "Demandé · En attente de sortie"
        statusRequestedWaitingStreaming = "Demandé · En attente de streaming"
        detailsTierSearching = "Recherche %s"
        detailsRequestForRelease = "Demander pour la sortie"
        detailsRequestMoreSeasons = "Demander plus de saisons"
        detailsRequestIntroUnreleased = "Pas encore sorti (%s). Demandez-le maintenant et il sera ajouté automatiquement dès sa sortie."
        detailsRequestIntroUnreleasedNoDate = "Ce titre n'est pas encore sorti. Demandez-le maintenant et il sera ajouté automatiquement dès sa sortie."
        detailsRequestIntroTheaters = "Actuellement au cinéma. Demandez-le maintenant et il sera ajouté dès sa sortie en streaming."
        detailsRequestSentUnreleased = "Demandé ! Il sera ajouté automatiquement dès sa sortie."
        detailsAdvancedOptions = "Options avancées"
        detailsHideAdvancedOptions = "Masquer les options avancées"
        detailsSelectAllMissing = "Manquantes"
        detailsSelectAllSeasons = "Toutes"
        detailsEpisodePressToRequest = "Appuyez sur OK pour demander"
        detailsAlreadyRequestedAirs = "Déjà demandé — diffusion %s"
        detailsAlreadyRequestedSoon = "Déjà demandé — bientôt disponible"
        requestsEmptyDownloading = "Aucun téléchargement en cours."
        requestsEmptyPending = "Aucune demande en attente."
        requestsEmptyAvailable = "Aucun titre demandé n'est encore prêt."
        requestsShowAll = "Afficher toutes les demandes"
        requestsOpenToWatch = "Ouvrir pour regarder"
        requestsViewDetails = "Voir les détails"
        searchMoviesAndShows = "Films et séries"
        searchNoResultsHint = "Essayez une autre orthographe ou choisissez une catégorie ci-dessus."
        searchClearText = "Effacer la recherche"
        profileSelectHint = "Choisissez votre profil pour commencer"
        profileManageHint = "Choisissez un profil pour modifier ses paramètres, sa langue ou son PIN"
    }
    "de" -> UiStrings(
        languageCode = "de",
        navHome = "Startseite",
        navShows = "Serien",
        navMovies = "Filme",
        navCollections = "Sammlungen",
        navLiveTv = "Live-TV",
        navNewAndPopular = "Neu & Beliebt",
        navMyList = "Meine Liste",
        navSearch = "Suche",
        navRequests = "Anfragen",
        actionPlay = "Abspielen",
        actionResume = "Fortsetzen",
        actionRequestHd = "HD Anfragen",
        actionRequest4k = "4K Anfragen",
        actionRequestMore = "Anfragen",
        actionTrailer = "Trailer",
        actionMoreInfo = "Mehr Infos",
        actionMarkWatched = "Als Gesehen Markieren",
        actionMarkUnwatched = "Als Ungesehen Markieren",
        actionExternalPlayer = "Externer Player",
        actionReportIssue = "Problem Melden",
        actionCustomizeHome = "Startseite Anpassen",
        actionWatchTogether = "Gemeinsam Schauen",
        actionApprove = "Genehmigen",
        actionDecline = "Ablehnen",
        actionCancel = "Abbrechen",
        labelExtras = "Extras & Specials",
        labelVersions = "Versionen & Editionen",
        labelChapters = "Kapitel",
        labelKidsLocked = "Anfragen Gesperrt (Kindermodus)",

        // Settings (0.7)
        navSettings = "Einstellungen",
        settingsTitle = "Einstellungen",
        settingsPlaybackSection = "Wiedergabe",
        settingsMatchCapsTitle = "An dieses TV-Gerät anpassen",
        settingsMatchCapsDesc = "Der Server wandelt alles um, was diese Box, der Fernseher oder der Receiver nicht abspielen kann: HDR auf einem SDR-Bildschirm, DTS ohne Receiver, fehlende Codecs. Nur ausschalten, wenn die Wiedergabe nach der Erkennung fehlerhaft aussieht.",
        settingsDetected = "Erkannt",
        settingsPassthroughTitle = "Audio-Passthrough",
        settingsPassthroughDesc = "Dolby- und DTS-Ton unverändert an einen kompatiblen Receiver oder eine Soundbar senden.",
        settingsDownmixTitle = "Stereo-Downmix",
        settingsDownmixDesc = "Surround-Ton für TV-Lautsprecher oder spätabends auf 2.0 heruntermischen.",
        settingsFrameRateTitle = "Bildrate anpassen",
        settingsAutoSkipIntroTitle = "Intros automatisch überspringen",
        settingsAutoSkipRecapTitle = "Rückblicke automatisch überspringen",
        settingsAutoplayNextTitle = "Nächste Folge automatisch abspielen",
        settingsSubtitlesSection = "Untertitel",
        settingsSubtitleSize = "Textgröße",
        settingsSubtitleColor = "Textfarbe",
        settingsSubtitleBackground = "Hintergrund",
        settingsSubtitleEdge = "Randstil",
        settingsSubtitlePosition = "Position",
        settingsSubtitlePreview = "So sehen die Untertitel aus.",
        settingsRemoteSection = "Fernsteuerung",
        settingsRemoteTitle = "Steuerung durch andere Jellyfin-Apps erlauben",
        settingsRemoteDesc = "Zeigt diesen Fernseher unter „Abspielen auf“ in Jellyfin im Web, auf Handys und Computern an. Diese können dann pausieren, spulen oder Nachrichten senden.",
        settingsConnected = "Mit Server verbunden",
        settingsConnecting = "Verbinden...",
        settingsDisconnected = "Nicht verbunden",
        settingsDiagnosticsSection = "Hilfe & Diagnose",
        settingsSendLogsTitle = "Logs an meinen Jellyfin-Server senden",
        settingsSendLogsDesc = "Speichert einen Bericht (Gerät, Wiedergabeunterstützung, aktuelles App-Log, letzter Absturz) auf deinem eigenen Server unter Dashboard > Logs. Anmelde-Tokens werden entfernt, und nichts wird anderswohin gesendet.",
        settingsSendingLogs = "Wird gesendet...",
        settingsLogsSent = "Auf deinem Server gespeichert als %s",
        settingsLogsDisabled = "Dein Server nimmt keine App-Logs an. Ein Admin kann „Client-Log-Upload erlauben“ unter Dashboard > Allgemein aktivieren.",
        settingsLogsFailed = "Logs konnten nicht gesendet werden: %s",
        settingsCrashPending = "Lumen wurde beim letzten Mal unerwartet beendet; dieser Bericht wird mitgesendet.",
        settingsServerSection = "Server & Konto",
        settingsServerTitle = "Serververbindung",
        settingsServerDesc = "Jellyfin- und Seerr-Adressen, Anmeldung und Nur-Jellyfin-Modus.",
        settingsAboutSection = "Info",
        settingsVersion = "Version %s",
        optionOn = "An",
        optionOff = "Aus",
        frameRateSeamless = "Nur nahtlos",
        frameRateAlways = "Immer",
        sizeSmall = "Klein",
        sizeMedium = "Mittel",
        sizeLarge = "Groß",
        sizeExtraLarge = "Sehr groß",
        backgroundNone = "Kein",
        backgroundLight = "Leicht",
        backgroundMedium = "Mittel",
        backgroundSolid = "Deckend",
        colorWhite = "Weiß",
        colorYellow = "Gelb",
        colorCyan = "Cyan",
        colorGreen = "Grün",
        colorGrey = "Hellgrau",
        edgeOutline = "Kontur",
        edgeDropShadow = "Schlagschatten",
        edgeRaised = "Erhaben",
        edgeNone = "Keiner",
        positionBottom = "Unten",
        positionRaised = "Angehoben",
        positionHigh = "Hoch",
        crashPromptTitle = "Lumen wurde unerwartet beendet",
        crashPromptBody = "Einen Bericht an deinen Jellyfin-Server senden, damit das Problem untersucht werden kann? Er bleibt auf deinem Server.",
        crashPromptSend = "Bericht senden",
        crashPromptDismiss = "Nicht jetzt",

        // Library browsing (0.7)
        libraryBrowseAll = "Alle anzeigen",
        libraryAllMovies = "Alle Filme",
        libraryAllShows = "Alle Serien",
        librarySort = "Sortieren",
        sortName = "A-Z",
        sortDateAdded = "Hinzugefügt",
        sortReleased = "Erscheinungsdatum",
        sortRating = "Bewertung",
        sortRandom = "Zufällig",
        libraryFilterAll = "Alle",
        libraryFilterUnwatched = "Ungesehen",
        libraryFilterWatched = "Gesehen",
        libraryFilterFavorites = "Favoriten",
        libraryAllGenres = "Alle Genres",
        libraryGenre = "Genre",
        libraryTitleCount = "%d Titel",
        libraryEmpty = "Nichts passt zu diesen Filtern.",
        libraryJumpHint = "Zu Buchstabe springen",

        // DVR (0.7)
        dvrRecord = "Aufnehmen",
        dvrRecordSeries = "Serie aufnehmen",
        dvrCancelRecording = "Aufnahme abbrechen",
        dvrCancelSeries = "Serienaufnahme abbrechen",
        dvrScheduled = "Geplante Aufnahmen",
        dvrNoneScheduled = "Keine Aufnahmen geplant",
        dvrRecordingSet = "Aufnahme geplant",
        dvrSeriesSet = "Serienaufnahme geplant",
        dvrCancelled = "Aufnahme abgebrochen",
        dvrFailed = "Aufnahme konnte nicht geändert werden: %s",
        dvrRecordingBadge = "REC",
        dvrWatchLive = "Live ansehen",
        dvrProgramOptions = "Sendungsoptionen"
    ).apply {
        // Common (0.8)
        commonRetry = "Erneut versuchen"
        commonGoBack = "Zurück"
        commonBack = "Zurück"
        commonClose = "Schließen"
        commonRefresh = "Aktualisieren"
        commonSave = "Speichern"
        commonSending = "Wird gesendet..."
        commonActive = "Aktiv"
        commonDefault = "Standard"
        commonMovie = "Film"
        commonSeries = "Serie"
        commonTvSeries = "TV-Serie"
        commonInLibrary = "In der Mediathek"
        commonDownloading = "Wird geladen"
        commonRequested = "Angefragt"
        commonMatchPercent = "%d%% Übereinstimmung"
        commonMinutesShort = "%d Min."
        commonUnknownError = "Unbekannter Fehler"
        commonError = "Fehler"
        commonNoActiveProfile = "Kein aktives Profil ausgewählt."
        libraryLoadFailed = "Mediathek konnte nicht geladen werden"
        watchedUpdateFailed = "Gesehen-Status konnte nicht aktualisiert werden: %s"
        myListUpdateFailed = "Meine Liste konnte nicht aktualisiert werden: %s"
        requestNeedsSeerr = "Verbinde Seerr in den Servereinstellungen, um Anfragen zu senden."
        requestsLockedKids = "Anfragen sind im Kindermodus für dieses Profil gesperrt."
        requestFailed = "Anfrage fehlgeschlagen: %s"
        requestedTitleFeedback = "„%s“ angefragt"
        requestedTitleQualityFeedback = "„%1\$s“ angefragt (%2\$s)"
        requestedMissingOne = "1 fehlender Titel angefragt"
        requestedMissingMany = "%d fehlende Titel angefragt"
        requestedMissingInOne = "1 fehlender Titel aus %s angefragt"
        requestedMissingInMany = "%1\$d fehlende Titel aus %2\$s angefragt"
        requestsSubmitFailed = "Anfragen konnten nicht gesendet werden"

        // Details screen (0.8)
        detailsTitleNotFound = "Titel nicht gefunden"
        detailsSeasonsEpisodes = "Staffeln & Folgen"
        detailsPartOf = "Teil von %s"
        detailsRequestMissing = "Fehlende anfragen (%d)"
        detailsMoreLikeThis = "Ähnliche Titel"
        detailsTrailersMore = "Trailer & mehr"
        detailsCast = "Besetzung"
        detailsPlayTrailer = "Trailer abspielen"
        detailsPlayExtra = "Extra abspielen"
        detailsRequest4kMore = "4K / mehr anfragen"
        detailsRequestHd4k = "HD / 4K anfragen"
        detailsInMyList = "In Meiner Liste"
        detailsReminderSet = "Erinnerung aktiv"
        detailsRemindMe = "Erinnern"
        detailsRemoveProgress = "Fortschritt entfernen"
        detailsCancelRequest = "Anfrage abbrechen"
        detailsTierAvailable = "%s verfügbar"
        detailsTierPartial = "%s teilweise"
        detailsTierDownloading = "%s wird geladen"
        detailsTierRequested = "%s angefragt"
        detailsTierNotInLibrary = "%s nicht in Mediathek"
        detailsNotOnServer = "Nicht auf Server"
        detailsRequestTitle = "„%s“ anfragen"
        detailsRequestIntro = "Qualitätsstufe, Radarr-/Sonarr-Server, Profil und Stammordner wählen:"
        detailsQualityHd = "HD (1080p)"
        detailsQuality4k = "4K Ultra HD (2160p)"
        detailsAlreadyInLibrary = "Bereits in der Mediathek"
        detailsAlreadyRequested = "Bereits angefragt"
        detailsStandardProfile = "Standardprofil Radarr / Sonarr"
        details4kProfile = "4K-Profil Radarr / Sonarr"
        detailsLoadingProfiles = "Radarr-/Sonarr-Profile werden geladen..."
        detailsSelectSeasons = "Staffeln wählen (%d ausgewählt):"
        detailsSendRequest = "Anfrage senden"
        detailsServer = "Server"
        detailsQualityProfile = "Qualitätsprofil"
        detailsRootFolder = "Stammordner"
        detailsIssueHint = "Wiedergabe- oder Untertitelproblem beschreiben (optional)"
        detailsReporting = "Wird gemeldet..."
        detailsSubmitIssue = "Problem melden"
        detailsLoadFailed = "Details konnten nicht geladen werden"
        detailsBlockedForProfile = "Dieser Titel ist für dieses Profil nicht verfügbar."
        detailsRequestSent = "Anfrage an Seerr gesendet!"
        detailsRequestCancelled = "Anfrage storniert"
        detailsCancelFailed = "Stornieren fehlgeschlagen: %s"
        detailsIssueNeedsSeerr = "Zum Melden von Problemen wird Seerr benötigt."
        detailsIssueReported = "Problem an Seerr gemeldet"
        detailsIssueFailed = "Problem konnte nicht gemeldet werden: %s"
        detailsMarkedWatched = "Als gesehen markiert"
        detailsMarkedUnwatched = "Als ungesehen markiert"
        detailsOpeningExternalPlayer = "Externer Player wird geöffnet..."
        detailsNoExternalPlayer = "Kein kompatibler externer Videoplayer installiert"
        detailsExternalPlayerFailed = "Externer Player fehlgeschlagen: %s"
        detailsAddedToMyList = "Zu Meiner Liste hinzugefügt"
        detailsRemovedFromMyList = "Aus Meiner Liste entfernt"
        detailsReminderAdded = "Erinnerung zum Erscheinen aktiviert"
        detailsReminderRemoved = "Erinnerung entfernt"
        detailsRemovedFromContinue = "Aus „Weiterschauen“ entfernt"
        issueVideo = "Videoproblem"
        issueAudio = "Ton asynchron / fehlt"
        issueSubtitle = "Untertitel"
        issueOther = "Sonstiges"

        // Home screen (0.8)
        homeProfileFallback = "Profil"
        homeLoadingHub = "Startseite im %s-Stil wird geladen…"
        homeMyListEmpty = "Deine Liste ist leer"
        homeMyListEmptyHint = "Füge Filme und Serien über das Banner oder die Detailseite hinzu, um sie hier zu finden."
        homeNoTitlesMatch = "Keine Titel für „%s“"
        homeNoTitlesMatchHint = "Wechsle zurück zu Alle oder wähle ein anderes Genre."
        homeNothingYet = "Hier gibt es noch nichts"
        homeNothingYetHint = "Deine Mediatheken haben keine Titel geliefert. Nutze „Aktualisieren“ im Menü für einen neuen Versuch."
        homeAppearance = "Darstellung"
        homeUpdate = "Update"
        homeAppUpdate = "App-Update"
        homeServers = "Server"
        homeFilterWatchNow = "Jetzt ansehen"
        homeFilterRequestable = "Anfragbar"
        homeJellyfinOnlyMode = "Nur-Jellyfin-Modus"
        homeKidsModeActive = "Kindermodus aktiv"
        homeSyncPlayChip = "SyncPlay: %s"
        homeRequestedDownloading = "Angefragt / wird geladen"
        homeAvailableToRequest = "Kann angefragt werden"
        homeRemoveFromMyList = "Aus Meiner Liste entfernen"
        homeAddToMyList = "Zu Meiner Liste hinzufügen"
        homeDetailsCastTrailers = "Details, Besetzung & Trailer"
        homeRemoveFromContinue = "Aus „Weiterschauen“ entfernen"
        homeNoCollections = "Keine Jellyfin-Sammlungen gefunden"
        homeNoCollectionsHint = "Lege in Jellyfin Sammlungen (BoxSets) an, um hier Filmreihen zu durchstöbern und fehlende Fortsetzungen zu ergänzen."
        homeCollectionsSubtitle = "Durchstöbere deine Jellyfin-Sammlungen und finde fehlende Teile jeder Filmreihe."
        homeCollectionEmpty = "Keine Titel in dieser Sammlung."
        homeMissingFromLibrary = "Fehlt in der Mediathek"
        homeDetails = "Details"
        homeJustArrived = "Neu da • %s"
        homeJustArrivedBody = "Deine Seerr-Anfrage ist heruntergeladen und bereit zum Ansehen."
        homeDismiss = "Ausblenden"
        homeLoadFailed = "Katalog konnte nicht geladen werden"
        homePresetSwitched = "UI-Stil auf %s umgestellt"
        homeLayoutSaved = "Startseiten-Layout gespeichert"
        homeMarkedWatched = "„%s“ als gesehen markiert"
        homeMarkedUnwatched = "„%s“ als ungesehen markiert"
        homeAddedToMyList = "„%s“ zu Meiner Liste hinzugefügt"
        homeRemovedFromMyList = "„%s“ aus Meiner Liste entfernt"
        homeContinueRemoveFailed = "Konnte nicht aus „Weiterschauen“ entfernt werden: %s"
        genreAll = "Alle Genres"
        genreAction = "Action"
        genreComedy = "Komödie"
        genreSciFi = "Sci-Fi"
        genreHorrorMystery = "Horror & Mystery"
        genreDrama = "Drama"
        genreCrime = "Krimi"
        genreThriller = "Thriller"
        genreDocumentary = "Doku"
        genreAnimation = "Animation"
        genreFamily = "Familie"
        genreFantasy = "Fantasy"
        genreRomance = "Romantik"
        genreReality = "Reality-TV"
        genreKids = "Kinder"
        genreHistory = "Geschichte & Krieg"
        genreMusic = "Musik"
        actionPlayMovie = "Film abspielen"
        actionPlayShow = "Serie abspielen"
        homeCategories = "Kategorien"
        homeCategoriesTitle = "Kategorien durchstöbern"
        homeContinueWatchingFor = "Weiterschauen für %s"
        badgeRecentlyAdded = "Neu hinzugefügt"
        badgeNewSeason = "Neue Staffel"
        badgeNewEpisode = "Neue Folge"
        upcomingTonight = "Heute Abend"
        upcomingToday = "Heute"
        upcomingTomorrow = "Morgen"
        upcomingInDays = "In %d Tagen"
        upcomingDatePattern = "d. MMM"
        upcomingNowInLibrary = "Jetzt in der Mediathek"
        upcomingDigital = "Digital"
        upcomingDisc = "DVD / Blu-ray"
        collectionOwnedOfTotal = "%1\$d von %2\$d in der Mediathek"
        collectionOwnedCount = "%d in der Mediathek"

        // Live TV guide (0.8)
        liveNoChannels = "Keine Live-TV-Sender gefunden"
        liveNoChannelsHint = "Richte im Jellyfin-Dashboard → Live-TV einen IPTV-/HDHomeRun-Tuner und einen XMLTV-Guide ein."
        liveGuideTitle = "Live-TV & Aufnahmen"
        liveChannelCount = "%d Sender verfügbar • Wähle einen Sender, um live einzuschalten."
        liveStream = "Livestream"
        liveOnNow = "JETZT • %s"
        liveUpNext = "DANACH"
        liveTuneIn = "Einschalten"
        liveDvrRecordings = "Aufnahmen"

        // Customize Home dialog (0.8)
        customizeTitle = "Startseite anpassen • %s"
        customizePinLibraries = "Jellyfin-Mediatheken als Reihen anheften"
        customizeStartupTab = "Start-Tab"
        customizeHideReorder = "Reihen ausblenden / sortieren"
        customizeShow = "Zeigen"
        customizeHide = "Ausblenden"
        customizeUp = "Hoch"
        customizeDown = "Runter"
        customizeSave = "Speichern"

        // SyncPlay dialog (0.8)
        syncPlayTitle = "SyncPlay • Gemeinsam schauen"
        syncPlayDefaultRoom = "Filmabend"
        syncPlayActiveRoom = "Aktiver Raum: %s"
        syncPlayViewers = "%1\$d Zuschauer • %2\$s"
        syncPlayLeave = "Raum verlassen"
        syncPlayNewName = "Name der Watch-Party"
        syncPlayCreate = "Watch-Party erstellen"
        syncPlayRooms = "Aktive Jellyfin-SyncPlay-Räume"
        syncPlayNoRooms = "Noch keine aktiven Räume. Erstelle oben einen und leg los!"
        syncPlayParticipants = "%1\$d Teilnehmer • %2\$s"
        syncPlayJoin = "Beitreten"
        syncPlayStarted = "SyncPlay-Raum gestartet: %s"
        syncPlayUnavailable = "SyncPlay nicht verfügbar: %s"
        syncPlayCheckJellyfin = "Prüfe Jellyfin"
        syncPlayJoined = "SyncPlay beigetreten: %s"
        syncPlayRoomFallback = "Raum"
        syncPlayJoinFailed = "SyncPlay-Beitritt fehlgeschlagen: %s"
        syncPlayLeft = "SyncPlay-Raum verlassen"
        syncPlayLeaveFailed = "SyncPlay konnte nicht verlassen werden: %s"
        syncPlayGroupFallback = "Gemeinsamer Filmabend"
        syncPlayNoticeLeft = "Du hast die Watch Party verlassen"
        syncPlayNoticeAccessDenied = "Jemand in der Gruppe hat keinen Zugriff auf diesen Titel"
        syncPlayNoticeUserJoined = "%s ist der Watch Party beigetreten"
        syncPlayNoticeUserLeft = "%s hat die Watch Party verlassen"
        syncPlayNoticeWaiting = "Warte, bis alle bereit sind..."
        syncPlayStatePlaying = "Läuft"
        syncPlayStatePaused = "Pausiert"
        syncPlayStateIdle = "Inaktiv"
        syncPlayStateWaiting = "Wartet"

        // App update dialog (0.8)
        updateAvailable = "Lumen %s verfügbar"
        updateReleaseLink = "GitHub-Release: %s"
        updateDownloadAndInstall = "Herunterladen & installieren"
        updateInstallNow = "Update installieren"
        updateAllowPermission = "Erlauben & installieren"
        updateRetry = "Erneut herunterladen"
        updateDownloading = "Update wird heruntergeladen…"
        updateDownloadingPercent = "Wird heruntergeladen… %1\$d%% (%2\$s / %3\$s)"
        updatePermissionHint = "Aktiviere „Unbekannte Apps installieren“ für Lumen in den TV-Einstellungen und kehre dann hierher zurück."
        updateReadyHint = "Update heruntergeladen. Wähle Update installieren, falls der Installer nicht automatisch geöffnet wurde."
        updateFailedPrefix = "Update fehlgeschlagen: %s"
        updateDownloadFailed = "Download fehlgeschlagen"
        updateInstallerUnavailable = "Der Android-Paketinstaller konnte nicht geöffnet werden."
        updateAutoToggleLabel = "Beim Öffnen automatisch aktualisieren"
        updateAutoToggleDesc = "Lädt neue Versionen beim Start automatisch herunter und fragt zur Installation"
        updateLater = "Später"
        settingsUpdatesSection = "App-Updates"
        settingsAutoUpdateTitle = "Automatische Updates"
        settingsAutoUpdateDesc = "Lädt neue Versionen beim Öffnen von Lumen automatisch herunter und startet den Installer"
        settingsCheckUpdatesTitle = "Nach Updates suchen"
        settingsCheckUpdatesDesc = "Aktuelle Version: %s · OK zum Prüfen drücken"
        settingsCheckingUpdates = "Suche nach Updates…"
        settingsUpdateUpToDate = "Du nutzt bereits die neueste Version (%s)"
        settingsUpdateFound = "Lumen %s ist verfügbar · OK zum Aktualisieren"
        settingsUpdateCheckFailed = "Konnte gerade nicht nach Updates suchen"

        // Player (0.8)
        playerSubtitleSyncHud = "Untertitel-Sync: %s"
        playerSkippedRecapUndo = "Rückblick übersprungen • Rückgängig"
        playerSkippedIntroUndo = "Intro übersprungen • Rückgängig"
        playerSkipRecap = "Rückblick überspringen"
        playerSkipIntro = "Intro überspringen"
        playerNextEpisode = "Nächste Folge"
        playerPause = "Pause"
        playerBack10 = "10 s zurück"
        playerForward10 = "10 s vor"
        playerEpisodes = "Folgen"
        playerAudioSubtitles = "Audio & Untertitel"
        playerCaptions = "Untertitel"
        playerAudio = "Audio"
        playerChapters = "Kapitel"
        playerCaptionStyle = "Untertitelstil"
        playerNoSubtitles = "Keine Untertitelspuren in diesem Stream"
        playerNoAudioTracks = "Standard-Audiospur"
        playerPlaybackSettings = "Wiedergabe"
        playerVideoStream = "Videostream"
        playerAudioInfo = "Audio: %s"
        playerQualityInfo = "Qualität: %1\$s • %2\$s"
        playerNextIn = "Nächste Folge in %d s"
        playerUpNext = "Als Nächstes"
        playerPlayNow = "Jetzt abspielen"
        playerWatchCredits = "Abspann ansehen"
        playerLive = "LIVE"
        playerSeekPreview = "Vorschau"
        playerSelectEpisode = "Wähle eine Folge zum Abspielen"
        playerNotOnJellyfin = "Nicht auf Jellyfin verfügbar"
        playerNowPlaying = "Läuft gerade"
        playerChaptersCount = "Kapitel (%d)"
        playerAudioTracks = "Audiospuren"
        playerAudioTrackN = "Audio %d"
        playerSubtitleTrackN = "Untertitel %d"
        playerRemoteSubtitleFallback = "Untertitel %s"
        playerChapterN = "Kapitel %d"
        playerTrailerResolveFailed = "Trailer-Stream konnte nicht geladen werden"
        playerInvalidItem = "Ungültige Medien-ID"
        playerNoProfile = "Kein aktives Jellyfin-Profil"
        playerInitFailed = "Wiedergabe konnte nicht gestartet werden"
        playerTranscodeFallback = "Direktwiedergabe nicht unterstützt – auf HLS-Transcodierung gewechselt (%s)"
        playerStreamError = "Fehler bei der Stream-Wiedergabe"
        playerPlaybackError = "Wiedergabefehler: %s"
        playerErrorSignInAgain = "Melde dich erneut bei dem Server an, auf dem dieser Titel liegt, um ihn abzuspielen"
        playerErrorNoEpisodes = "Keine abspielbaren Folgen für %s gefunden"
        playerErrorNoSources = "Jellyfin hat keine abspielbaren Medienquellen geliefert"
        playerErrorNotSignedIn = "Nicht bei diesem Server angemeldet"
        playerNoRemoteSubtitles = "Keine Online-Untertitel für %s gefunden"
        playerSubtitleSearchFailed = "Untertitelsuche fehlgeschlagen: %s"
        playerSubtitleDownloaded = "Untertitel heruntergeladen – Spur wird neu geladen…"
        playerSubtitleDownloadFailed = "Download fehlgeschlagen: %s"
        playerSubtitleDownloads = "%d Downloads"
        playerChannelBanner = "K %1\$s · %2\$s"
        playerOpenWithExternal = "Mit externem Player öffnen"
        playerAssEngine = "ASS-/SSA-Untertitel"
        playerAssTrackN = "ASS-Spur %s"
        playerSubtitleSync = "Untertitel-Sync (%s)"
        playerSubtitleSyncBitmap = "Nur Text-Untertitel – Bildspuren (PGS/VobSub) lassen sich nicht verschieben."
        playerSearchSubtitles = "Untertitel suchen / laden"
        playerSearching = "Suche…"
        playerSpeed = "Geschwindigkeit"
        playerVideoQuality = "Videoqualität"
        playerAudioRouting = "Heimkino & Audioausgabe"
        playerPassthrough = "Audio-Passthrough (HDMI / Atmos / DTS)"
        playerDownmix = "Stereo-2.0-Downmix (Nacht / Soundbar)"
        playerAutomation = "Automatik & Anzeige"
        playerSubtitleSize = "Untertitelgröße"
        playerSubtitleBackground = "Untertitelhintergrund"
        playerStreamInfo = "Stream-Infos einblenden"
        qualityAuto = "Auto (Direktwiedergabe)"
        assStyled = "Formatiert (ASS)"
        assBurnIn = "Server-Einbrennen"
        assPlain = "Nur Text"

        // Profiles (0.8)
        profileDone = "Fertig"
        profileManage = "Profile verwalten"
        profileWhoIsWatching = "Wer schaut gerade?"
        profileSignInPassword = "Mit Passwort anmelden"
        profileQuickConnect = "Quick Connect"
        profileQuickConnectHint = "Öffne Jellyfin oder Seerr auf Handy oder Computer → Quick Connect und gib diesen Code ein:"
        profileWaitingApproval = "Warte auf Bestätigung…"
        profileDetectedAccounts = "Gefundene Jellyfin-Konten:"
        profileUsername = "Jellyfin-Benutzername"
        profilePassword = "Passwort"
        profileSigningIn = "Anmeldung..."
        profileSignIn = "Anmelden"
        profileUseQuickConnect = "Quick Connect nutzen"
        profileUsePassword = "Passwort nutzen"
        profileEnterPin = "PIN für %s eingeben"
        profileSettingsTitle = "Profileinstellungen • %s"
        profileTabAppearance = "Darstellung & Sprache"
        profileTabTheater = "Heimkino"
        profileTabKids = "Kinder & PIN"
        profileUiPreset = "UI-Stil"
        profileAppLanguage = "App-Sprache"
        profileMetadataLanguage = "Sprache für Metadaten / Seerr"
        profileAutoplayPreviews = "Vorschauen beim Stöbern automatisch abspielen"
        profilePassthrough = "HDMI-Audio-Passthrough (TrueHD / DTS-HD / EAC3)"
        profileDownmix = "Stereo-Downmix (TV-Lautsprecher / Nachtmodus)"
        profileAssSubtitles = "ASS-/SSA-Anime-Untertitel"
        profilePreferredLanguage = "Bevorzugte Audio-/Untertitelsprache"
        profileAudioChip = "Ton: %s"
        profileSubtitleChip = "UT: %s"
        profileKidsMode = "Kinderprofil (Jugendschutz)"
        profileAllowKidsRequests = "Seerr-Anfragen im Kindermodus erlauben"
        profileMaxRating = "Höchste erlaubte Altersfreigabe"
        ratingAll = "Alle Altersstufen (ohne Einschränkung)"
        ratingTeen = "Jugendliche (PG-13 / TV-14)"
        ratingFamily = "Familie (PG / TV-PG)"
        ratingKids = "Nur Kinder (G / TV-Y)"
        profilePinLocked = "Profil-PIN (gesperrt)"
        profileSetPin = "4-stellige Profil-PIN festlegen"
        profilePinNewPlaceholder = "•••• (neue 4 Ziffern)"
        profilePinPlaceholder = "4 Ziffern (optional)"
        profileRemovePin = "PIN entfernen"
        profilePinInvalid = "Die PIN muss genau 4 Ziffern haben."
        profileConfirmDelete = "Löschen bestätigen"
        profileDelete = "Profil löschen"
        profileEdit = "Profil bearbeiten"
        profilePinProtected = "PIN-geschützt"
        profileAdd = "Profil hinzufügen"
        profilePinIncorrect = "Falsche PIN. Versuche es erneut."
        profilePinLockedOut = "Zu viele Fehlversuche. Versuche es in %d s erneut."
        profileInvalidCredentials = "Jellyfin-Benutzername oder Passwort ist falsch."
        profileSignInForbidden = "Anmeldung verweigert (HTTP 403). Prüfe die Kontoberechtigungen."
        profileSignInFailed = "Anmeldung fehlgeschlagen"
        profileQuickConnectDisabled = "Quick Connect ist auf diesem Server nicht aktiviert – melde dich unten mit deinem Passwort an."
        profileQuickConnectExpired = "Der Quick-Connect-Code ist abgelaufen oder der Server antwortet nicht mehr – melde dich mit deinem Passwort an oder wechsle zurück zu Quick Connect, um einen neuen Code zu erhalten."

        // UI presets (0.8)
        presetPickerTitle = "Darstellung & UI-Stil"
        presetPickerSubtitle = "Layout und Look für %s anpassen"
        presetNetflixDesc = "Tabs oben • Großes Banner • Top-10-Ziffern • Karminroter Akzent"
        presetAppleTvDesc = "Schwebende Glasleiste • Hohes randloses Titelbild • 16:9-Karten"
        presetDisneyDesc = "Kopfleiste oben • Mitternachtsblauer Hintergrund • Elektrisch blaues Leuchten"

        // Requests screen (0.8)
        requestsTitle = "Anfragen & Downloads"
        requestsSubtitle = "Verfolge angefragte Filme & Serien • Automatische Aktualisierung"
        requestsSubtitleJellyfinOnly = "Anfragen sind nicht eingerichtet • Verbinde einen Server in den Einstellungen"
        requestsSeerrNotConnected = "Anfragen nicht eingerichtet"
        requestsSeerrNotConnectedHint = "Bitte deinen Administrator, Seerr in den Servereinstellungen zu verbinden."
        requestsEmpty = "Noch keine Anfragen — suche nach einem Film oder einer Serie, um sie anzufragen."
        requestsRequestedBy = "Angefragt von %1\$s • %2\$s"
        requestsFilterAvailable = "Bereit"
        requestsLoadFailed = "Anfragen konnten nicht geladen werden"
        requestsApproved = "„%s“ genehmigt"
        requestsDeclined = "„%s“ abgelehnt"
        requestsApproveFailed = "Genehmigen fehlgeschlagen"
        requestsDeclineFailed = "Ablehnen fehlgeschlagen"

        // Search screen (0.8)
        searchVoicePrompt = "Filme, Serien oder Schauspieler suchen"
        searchPlaceholderSeerr = "Filme, Serien oder Schauspieler suchen..."
        searchPlaceholderLibrary = "Filme, Serien oder Schauspieler suchen..."
        searchVoice = "Sprachsuche"
        searchFilmography = "Filmografie • %s"
        searchGenreHeader = "Genre • %s"
        searchClear = "Löschen"
        searchTopSearches = "Top-Suchanfragen"
        searchTypeHint = "Gib einen Film, eine Serie oder einen Schauspieler ein."
        searchNoMatches = "Keine passenden Titel gefunden."
        searchNoResults = "Keine Ergebnisse für „%s“"
        searchPeople = "Personen"
        searchFilmographyFallback = "Filmografie"

        // Setup screen (0.8)
        setupTitle = "Server einrichten"
        setupUpdateReady = "Update %s bereit"
        setupIntro = "Füge deinen Jellyfin-Server hinzu (optional einen Seerr-v3+-Anfrageserver). Unterwegs wechseln lokale LAN-URLs automatisch zu den Remote-URLs."
        setupJellyfinUrl = "Jellyfin-Server-URL (primär / remote)"
        setupJellyfinUrlPlaceholder = "https://jellyfin.example.com oder http://192.168.1.100:8096"
        setupJellyfinLocalUrl = "Lokale Jellyfin-LAN-URL (optional, Ausfallsicherung)"
        setupJellyfinOnlyDesc = "Seerr/Jellyseerr überspringen und direkt die Jellyfin-Mediathek durchsuchen"
        setupSeerrUrl = "Seerr-v3+-/Jellyseerr-URL (primär / remote)"
        setupSeerrLocalUrl = "Lokale Seerr-LAN-URL (optional, Ausfallsicherung)"
        setupSeerrApiKey = "Seerr-API-Schlüssel (optional – aus den Seerr-Einstellungen)"
        setupSeerrApiKeyPlaceholder = "Leer lassen, um dich automatisch mit deinem Jellyfin-Konto anzumelden"
        setupSelfSigned = "Selbstsignierten HTTPS-Zertifikaten vertrauen"
        setupSelfSignedDesc = "Nützlich für Homelab-Reverse-Proxys mit lokaler CA"
        setupConnect = "Verbinden & weiter"
        setupDiscovery = "Automatische LAN-Suche"
        setupDiscoveryScanning = "Suche nach Jellyfin-Servern über UDP 7359…"
        setupDiscoveryNone = "Noch keine Server gefunden. Drücke „Suchen“, um dein LAN zu durchsuchen."
        setupCompanion = "Einrichtung per Handy"
        setupCompanionHint = "Keine Lust, URLs per Fernbedienung einzutippen? Scanne mit dem Handy im selben WLAN und füge sie direkt ein:"
        setupCompanionQr = "QR-Code zur Einrichtung"
        setupCompanionOffline = "Verbinde den Fernseher per WLAN / Ethernet, um die Einrichtung per Handy zu starten."
        setupScanNetwork = "Netzwerk durchsuchen"
        setupScanning = "Suche…"
        setupScan = "Suchen"
        setupCompanionReceived = "Einstellungen vom Handy empfangen! Bereit zum Verbinden."
        setupJellyfinOnlyEnabled = "Nur-Jellyfin-Modus aktiviert (Seerr-Anfragen optional)"
        setupFoundServers = "%d Jellyfin-Server in deinem Netzwerk gefunden."
        setupSelectedServer = "Ausgewählt: %1\$s (%2\$s)"
        setupNeedJellyfinUrl = "Gib eine Jellyfin-URL ein oder wähle einen gefundenen Server."
        setupNeedSeerrUrl = "Gib eine Seerr-URL ein oder aktiviere den Nur-Jellyfin-Modus."
        setupTesting = "Serververbindungen werden getestet..."
        setupConnected = "Verbunden mit %1\$s (%2\$s)"
        setupConnectionFailed = "Verbindung fehlgeschlagen: %s"
        setupCheckUrls = "Prüfe URLs und Netzwerk"

        // Hero banner & cards (0.8)
        heroFilm = "FILM"
        heroTop10RankMovies = "Platz %d bei Filmen heute"
        heroTop10RankShows = "Platz %d bei Serien heute"
        heroSeries = "SERIE"
        heroFeaturedFilm = "FILM-TIPP"
        heroFeaturedSeries = "SERIEN-TIPP"
        heroViewProgress = "Fortschritt"
        heroTogglePreviewAudio = "Vorschauton ein/aus"
        cardDownloading = "Wird geladen..."
        cardPartial = "Teilweise"
        cardBadgePlay = "ABSPIELEN"
        cardBadgeRequest = "+ ANF"
        cardCollection = "SAMMLUNG"
        cardTopRank = "TOP %d"
        cardHoldOk = "OK halten"
        profileMenuSwitchProfile = "Profil wechseln"
        homeFilterAllTitles = "Alle Titel"
        cardTimeLeft = "noch %s"
        librarySortFilter = "Sortieren & Filtern"
        librarySortBy = "Sortieren nach"
        libraryShow = "Anzeigen"
        detailsMore = "Mehr"
        detailsTabEpisodes = "Episoden"
        detailsTabCollection = "Sammlung"
        profileParentPinName = "ein Elternprofil"
        serversSection = "Weitere Server"
        serversAddTitle = "Weiteren Server hinzufügen"
        serversAddDesc = "Füge die Jellyfin-Mediathek eines Freundes zu Startseite, Suche und deinen Mediatheken hinzu. Anfragen, Live-TV und Gemeinsam Schauen bleiben auf deinem eigenen Server."
        serverStatusOnline = "Angemeldet als %s"
        serverStatusOffline = "Dieser Server ist gerade nicht erreichbar. Seine Titel sind ausgeblendet, bis er wieder da ist."
        serverStatusAuth = "Dieser Server hat dich abgemeldet. Auswählen, um dich erneut anzumelden."
        serverStatusNotSignedIn = "Dieses Profil ist hier nicht angemeldet. Auswählen, um dich anzumelden."
        serverBitrateTitle = "Streaming-Qualitätslimit für %s"
        serverBitrateNoLimit = "Kein Limit"
        serverRemove = "%s entfernen"
        serverRemoveDesc = "Seine Titel verschwinden für alle Profile von diesem Fernseher. Auf dem Server wird nichts gelöscht."
        serverRemoveConfirm = "Erneut auswählen, um %s zu entfernen"
        serverSignIn = "Anmelden"
        serverSignInAgain = "Erneut anmelden"
        serverReSignInTitle = "Erneut bei %s anmelden"
        serverReSignInBody = "Dieser Server akzeptiert die gespeicherte Anmeldung nicht mehr (vielleicht wurde das Passwort geändert). Seine Titel sind ausgeblendet, bis du dich erneut anmeldest. Alles andere funktioniert weiter."
        serverReSignInLater = "Später"
        addServerIntro = "Gib die Adresse des anderen Jellyfin-Servers ein. Ist er in diesem Netzwerk, wähle ihn aus der Liste. Die Anmeldung folgt im nächsten Schritt."
        addServerAddress = "Serveradresse"
        addServerLocalAddress = "Adresse in diesem Netzwerk (optional)"
        addServerTrustSelfSigned = "Dem selbstsignierten Zertifikat dieses Servers vertrauen"
        addServerContinue = "Weiter"
        addServerChecking = "Wird geprüft..."
        addServerPhoneHint = "Oder gib die Adresse auf deinem Handy ein: Scanne den Code im selben WLAN."
        addServerSignInTitle = "Bei %s anmelden"
        addServerSignInHint = "Dein Benutzername aus diesem Profil ist bereits eingetragen. Gib das Passwort deines Kontos auf diesem Server ein. Gespeichert wird nur das Anmelde-Token, nie das Passwort."
        addServerUsername = "Benutzername"
        addServerPassword = "Passwort"
        addServerSigningIn = "Anmeldung..."
        addServerUseQuickConnect = "Quick Connect nutzen"
        addServerUsePassword = "Stattdessen Passwort nutzen"
        addServerQuickConnectHint = "Öffne auf einem Gerät, auf dem du bereits bei %s angemeldet bist, Quick Connect und gib diesen Code ein:"
        addServerQuickConnectWaiting = "Warte auf Bestätigung..."
        addServerSyncing = "Angemeldet. Mediathek von %s wird hinzugefügt..."
        addServerErrorUsername = "Gib einen Benutzernamen ein."
        addServerErrorCredentials = "Anmeldung als %s fehlgeschlagen. Prüfe das Passwort, versuche einen anderen Benutzernamen oder nutze Quick Connect."
        addServerErrorQuickConnect = "Quick Connect ist auf diesem Server nicht verfügbar. Melde dich stattdessen mit einem Passwort an."
        addServerErrorQuickConnectExpired = "Der Quick-Connect-Code wurde nicht rechtzeitig bestätigt. Versuche es erneut oder nutze ein Passwort."
        homeServerOffline = "%s ist offline. Alles andere wird angezeigt."
        homeServerNeedsSignIn = "%s erfordert eine neue Anmeldung (Einstellungen > Weitere Server)."
        homeNothingForProfileHint = "Hier ist nichts für dieses Profil freigegeben. Titel ohne Altersfreigabe werden in Kinder- und eingeschränkten Profilen ausgeblendet."
        playerBurnInBadge = "Eingebrannt"
        playerForcedBadge = "Erzwungen"
        playerBitmapBurnInSection = "Bild-Untertitel (Server-Einbrennen)"
        playerAudioSync = "Audio-Sync (%s)"
        playerAudioSyncHud = "Audio-Sync: %s"
        playerAudioSyncHint = "Gilt für decodiertes PCM-Audio (bei HDMI-Passthrough umgangen)."
        playerAspectRatio = "Seitenverhältnis / Zoom"
        resizeModeFit = "Anpassen"
        resizeModeFill = "Ausfüllen / Zuschneiden"
        resizeModeStretch = "Strecken"
        playerSleepTimer = "Sleep-Timer"
        sleepTimerEndOfVideo = "Ende des Videos"
        sleepTimerHudSet = "Sleep-Timer gesetzt: %s"
        sleepTimerHudCancelled = "Sleep-Timer abgebrochen"
        sleepTimerHudTriggered = "Sleep-Timer abgelaufen — Wiedergabe pausiert"
        sleepTimerMinutesShort = "%d Min."
        playerStillWatchingTitle = "Schaust du noch zu?"
        playerStillWatchingBody = "Als Nächstes: %s"
        playerStillWatchingContinue = "Weiterschauen"
        playerStillWatchingExit = "Player beenden"
        statsPlayMethod = "Wiedergabemethode: %s"
        statsPlayMethodDirectPlay = "Direktwiedergabe"
        statsPlayMethodDirectStream = "Direct Stream / Remux"
        statsPlayMethodTranscode = "Transkodierung"
        statsTranscodeReasons = "Grund: %s"
        statsVideoLine = "Video: %s"
        statsAudioLine = "Audio: %s"
        statsDecoderLine = "Decoder: %s"
        statsBufferDroppedLine = "Puffer: %.1fs • Verworfen: %d"
        settingsSoftwareAudioTitle = "Software-Audiodecodierung"
        settingsSoftwareAudioDesc = "Decodiert AC3, E-AC3, DTS und TrueHD lokal mit FFmpeg zu PCM, damit Video ohne HDMI-Passthrough direkt abgespielt werden kann."
        settingsSubtitleModeTitle = "Untertitelmodus"
        subtitleModeDefault = "Standard"
        subtitleModeSmart = "Intelligent"
        subtitleModeOnlyForced = "Nur erzwungene"
        subtitleModeAlways = "Immer"
        subtitleModeNone = "Aus"
        settingsBingeLimitTitle = "„Schaust du noch zu?“-Abfrage"
        settingsBingeLimitDesc = "Pausiert nach dieser Anzahl automatisch gestarteter Episoden in Folge."
        settingsBingeEpisodes = "%d Episoden"
        settingsHomeBitrateTitle = "Streaming-Limit des Heimservers"
        // Phase 2
        rowNextUp = "Als Nächstes"
        rowContinueWatching = "Weiterschauen"
        rowReadyToWatch = "Bereit zum Schauen • Deine Erinnerungen"
        rowGemsForYou = "Perlen für dich"
        rowTodaysTopPicks = "Deine Top-Tipps für heute"
        rowAwardWinningTv = "Preisgekrönte Serien"
        rowTop10TvToday = "Top 10 Serien heute"
        rowTop10MoviesToday = "Top 10 Filme heute"
        rowTop10TvIn = "Top 10 Serien heute · %s"
        rowTop10MoviesIn = "Top 10 Filme heute · %s"
        rowBecauseYouWatched = "Weil du %s geschaut hast"
        rowBecauseYouWatchedGeneric = "Weil du es geschaut hast"
        rowSeasonalPicksGeneric = "Saisonale Auswahl"
        rowSeasonalRomance = "Date Night & Romantik"
        rowSeasonalSummer = "Sommer-Blockbuster"
        rowSeasonalSpooky = "Gruseliges für die Saison"
        rowSeasonalAutumn = "Gemütlicher Herbst & Thanksgiving"
        rowSeasonalHoliday = "Festtags-Favoriten"
        rowSeasonalChristmas = "Weihnachten & Festtags-Favoriten"
        rowSeasonalHolidayRomCom = "Weihnachtskomödien & Romantik"
        rowSeasonalHolidayFamily = "Weihnachtsklassiker für die ganze Familie"
        rowSeasonalNewYears = "Zum Jahreswechsel"
        rowSeasonalFreshStarts = "Neuanfänge & Wohlfühl-Tipps"
        rowSeasonalWinter = "Winternächte & Schnee-Thriller"
        rowSeasonalAwards = "Preisverleihungs-Highlights"
        rowSeasonalValentines = "Valentinstag & Date Night"
        rowSeasonalRomComs = "Herzklopfen & Rom-Coms"
        rowSeasonalStPatricks = "St. Patrick's Day & irische Favoriten"
        rowSeasonalEaster = "Ostern & Frühlings-Favoriten"
        rowSeasonalSpring = "Wohlfühl-Tipps für den Frühling"
        rowSeasonalMothersDay = "Muttertag & herzerwärmende Geschichten"
        rowSeasonalFathersDay = "Vatertags-Favoriten"
        rowSeasonalSummerEscapes = "Roadtrips & Sommer-Auszeiten"
        rowSeasonalEarlyAutumn = "Schulstart & gemütlicher Herbst"
        rowSeasonalSpookyThrillers = "Gruselklassiker & Thriller"
        rowSeasonalSpookyFamily = "Gruselspaß für die ganze Familie"
        rowSeasonalFamilyComedies = "Herzerwärmende Familienkomödien"
        rowSeasonalAcclaimed = "Von der Kritik gefeierte Filme"
        rowNewOnDigital = "Neu digital & im Streaming"
        rowRecentlyAdded = "Kürzlich hinzugefügt"
        rowNeedALaugh = "Lust auf was zum Lachen?"
        rowAnimationCriticsLove = "Animation, die Kritiker lieben"
        rowBlockbusterMovies = "Blockbuster-Filme"
        rowMovieComedies = "Komödien"
        rowMovieActionAdventure = "Action- & Abenteuerfilme"
        rowMovieHorror = "Horrorfilme"
        rowMovieDrama = "Dramen"
        rowMovieFamilyAnimation = "Animation für die ganze Familie"
        rowMovieSciFi = "Science-Fiction-Filme"
        rowAwardWinningTvDramas = "Preisgekrönte Dramaserien"
        rowThirtyMinuteHits = "Wenig Zeit? Probier diese 30-Minuten-Hits"
        rowImaginativeTv = "Fantasievolle Serien"
        rowFamiliarTvFavorites = "Vertraute Lieblingsserien"
        rowTvComedies = "Comedyserien"
        rowNewOnLumen = "Neu auf Lumen"
        rowTvCrime = "Krimiserien"
        rowAiringThisWeek = "Neue Folgen diese Woche"
        rowComingToStreamingDvd = "Demnächst im Streaming & auf DVD"
        rowComingSoonTv = "Demnächst • Serien"
        rowWatchItAgain = "Nochmal schauen"
        rowLibraryMovies = "Filme in deiner Mediathek"
        rowLibraryShows = "Serien in deiner Mediathek"
        rowGenreInLibrary = "In deiner Mediathek • %s"
        rowGenreTop10Movies = "Top 10 Filme · %s"
        rowGenreMoreMovies = "Mehr Filme · %s"
        rowGenreTop10Tv = "Top 10 Serien · %s"
        rowGenreMoreTv = "Mehr Serien · %s"
        rowTop10OnService = "Top 10 auf %s"
        rowTrendingNow = "Gerade angesagt"
        rowJustAddedToServer = "Neu auf deinem Server"
        rowSavedShows = "Gespeicherte Serien"
        rowSavedMovies = "Gespeicherte Filme"
        cardUpNext = "Als Nächstes"
        settingsMergeNextUpTitle = "Als Nächstes in Weiterschauen einbinden"
        settingsMergeNextUpDesc = "Kommende Episoden zusammen mit laufenden Titeln statt in einer separaten Zeile anzeigen."
        actionLibraries = "Mediatheken"
        librariesDialogTitle = "Deine Mediatheken"
        librariesEmpty = "Keine Videomediatheken gefunden."
        libraryFolderView = "Ordneransicht"
        libraryGridView = "Alle Titel"
        libraryFolderBadge = "ORDNER"
        playlistsSectionTitle = "Wiedergabelisten"
        playlistsEmpty = "Noch keine Wiedergabelisten."
        playlistItemCount = "%d Einträge"
        playlistCreateNew = "Neue Wiedergabeliste erstellen"
        playlistNameHint = "Name der Wiedergabeliste"
        playlistAddedFeedback = "Zu %s hinzugefügt"
        playlistCreatedFeedback = "Wiedergabeliste %s erstellt"
        playlistRemovedFeedback = "Aus Wiedergabeliste entfernt"
        actionAddToPlaylist = "Zur Wiedergabeliste"
        actionRemoveFromPlaylist = "Aus Wiedergabeliste entfernen"
        actionPlayAll = "Alle abspielen"
        actionShuffle = "Zufallswiedergabe"
        playerQueuePosition = "Warteschlange %s"
        playerPreviousTrack = "Vorheriger"
        actionPlayFromBeginning = "Von Anfang an abspielen"
        actionMarkSeasonWatched = "Staffel als gesehen markieren"
        actionMarkSeasonUnwatched = "Staffel als ungesehen markieren"
        actionMediaInfo = "Medieninfos"
        mediaInfoDialogTitle = "Medieninfos"
        mediaInfoFile = "Datei"
        mediaInfoContainer = "Container"
        mediaInfoSize = "Größe"
        mediaInfoBitrate = "Bitrate"
        mediaInfoStreams = "Spuren"
        mediaInfoStreamVideo = "Video"
        mediaInfoStreamAudio = "Audio"
        mediaInfoStreamSubtitle = "Untertitel"
        episodeCodeTitle = "S%1\$d E%2\$d · %3\$s"
        actionTrackPicker = "Audio & Untertitel"
        trackPickerTitle = "Audio & Untertitel wählen"
        trackPickerPlayWithSelection = "Mit gewählten Spuren abspielen"
        actionDeleteItem = "Vom Server löschen"
        deleteConfirmTitle = "„%s“ löschen?"
        deleteConfirmBody = "Dadurch wird die Mediendatei dauerhaft von deinem Jellyfin-Server gelöscht. Dies kann nicht rückgängig gemacht werden."
        deleteConfirmStep1 = "Ja, ich möchte dies löschen"
        deleteConfirmStep2 = "Dauerhaftes Löschen bestätigen"
        deleteSuccessFeedback = "Vom Server gelöscht"
        deleteFailed = "Element konnte nicht gelöscht werden"
        playlistAddFailed = "Konnte nicht zur Wiedergabeliste hinzugefügt werden"
        playlistCreateFailed = "Wiedergabeliste konnte nicht erstellt werden"
        playlistWrongServer = "Dieser Titel ist nicht auf dem Server mit deinen Wiedergabelisten."
        liveViewList = "Liste"
        liveViewGrid = "EPG-Raster"
        liveFilterAll = "Alle"
        liveFilterFavorites = "Favoriten"
        liveFilterMovies = "Filme"
        liveFilterSports = "Sport"
        liveFilterNews = "Nachrichten"
        liveFilterKids = "Kinder"
        liveFilterEmpty = "Keine Sender für diesen Filter"
        liveFavoriteAdd = "Als Favorit markieren"
        liveFavoriteRemove = "Aus Favoriten entfernen"
        liveGridEarlier = "Früher"
        liveGridNow = "Jetzt"
        liveGridLater = "Später"
        liveNoProgramData = "Keine Programmdaten"
        dvrPrePadding = "Vorlaufzeit"
        dvrPostPadding = "Nachlaufzeit"
        dvrPaddingMinutes = "%d Min."
        dvrRecordNewOnly = "Nur neue Folgen"
        dvrRecordAnyChannel = "Auf jedem Sender aufnehmen"
        playerChannels = "Sender"
        playerChannelsTitle = "Live-Sender"
        playerCinemaIntroBadge = "Kino-Intro"
        playerSkipCinemaIntro = "Intro überspringen"
        settingsLivingRoomSection = "Wohnzimmer"
        settingsScreensaverTitle = "OLED-Bildschirmschoner"
        settingsScreensaverMinutes = "%d Min."
        settingsCinemaIntrosTitle = "Kino-Intros"
        settingsCinemaIntrosDesc = "Jellyfin-Intros vor dem Start eines Films von Anfang an abspielen."
        settingsThemeSongsTitle = "Titelmusik"
        settingsThemeSongsDesc = "Titelmusik auf Film- und Seriendetailseiten leise im Hintergrund abspielen."
        screensaverWakeHint = "Beliebige Taste drücken zum Aufwecken"
        playerSkipCredits = "Abspann überspringen"
        playerSkipCommercial = "Werbung überspringen"
        playerSkipPreview = "Vorschau überspringen"
        playerSkippedCommercialUndo = "Werbung übersprungen • Rückgängig"
        playerSkippedPreviewUndo = "Vorschau übersprungen • Rückgängig"
        playerNightMode = "Nachtmodus · Dialoge verstärken"
        playerNightModeHint = "Gleicht laute Szenen und leise Dialoge aus. Dolby und DTS, die per Passthrough an einen Receiver gehen, bleiben unverändert."
        searchRecent = "Letzte Suchen"
        searchClearRecent = "Löschen"
        playerYoureWatching = "Du siehst gerade"
        playerPausedLabel = "Pausiert"
        playerMoreLikeThis = "Ähnliche Titel"
        actionRateLike = "Gefällt mir"
        actionRateDislike = "Nichts für mich"
        actionRateLiked = "Gefällt dir · Rückgängig"
        actionRateDisliked = "Nichts für mich · Rückgängig"
        detailsRatingSaved = "Danke, das fließt in deine Vorschläge ein."
        detailsRatingCleared = "Bewertung entfernt."
        detailsRatingFailed = "Bewertung konnte nicht gespeichert werden: %s"
        settingsAutoSkipCommercialsTitle = "Werbung und Vorschauen automatisch überspringen"
        settingsAccessibilitySection = "Bedienungshilfen"
        settingsAudioDescriptionTitle = "Audiodeskription bevorzugen"
        settingsAudioDescriptionDesc = "Spielt die Tonspur mit Audiodeskription in deiner Sprache, wenn ein Titel eine hat."
        settingsTextSizeTitle = "Textgröße"
        settingsReduceMotionTitle = "Bewegung reduzieren"
        settingsReduceMotionDesc = "Kein Zoom auf fokussierten Karten und Tasten und keine bewegten Trailer auf der Startseite."
        settingsHighContrastTitle = "Fokus mit hohem Kontrast"
        settingsHighContrastDesc = "Ein dickerer, hellgelber Rahmen um das fokussierte Element."
        playerAutoSkipCommercials = "Werbung und Vorschauen überspringen"
        playerReplayWithSubtitles = "10 s mit Untertiteln wiederholen"
        errorHttpAuthRequired = "Anmeldung erforderlich (HTTP %d) – melde dein Profil erneut an oder füge in den Servereinstellungen einen Seerr-API-Schlüssel hinzu"
        errorHttpNotFound = "Titel auf dem Server nicht gefunden (HTTP %d)"
        errorHttpAlreadyRequested = "Dieser Titel wurde bereits angefragt (HTTP %d)"
        errorHttpServer = "Serverfehler (HTTP %d) – prüfe, ob Jellyfin und Seerr laufen"
        // 0.9.8
        rowTraktRecommended = "Für dich empfohlen auf Trakt"
        settingsTraktTitle = "Trakt verbinden"
        settingsTraktDesc = "Fügt deine persönlichen Trakt-Empfehlungen zur Startseite dieses Profils hinzu."
        settingsTraktConnected = "Verbunden. Zum Trennen drücken."
        settingsTraktCode = "Öffne auf dem Handy %1\$s und gib %2\$s ein. Zum Abbrechen drücken."
        settingsTraktExpired = "Der Code ist abgelaufen. Zum Wiederholen drücken."
        settingsTraktDenied = "Die Anmeldung wurde abgelehnt."
        settingsTraktFailed = "Verbindung fehlgeschlagen: %s"
        rowTopPicksFor = "Top-Tipps für %s"
        rowBecauseYouLiked = "Weil dir %s gefallen hat"
        rowUnwatchedInLibrary = "Noch nicht gesehen in deiner Bibliothek"
        rowHiddenGems = "Verborgene Perlen auf deinem Server"
        rowForgottenInLibrary = "Vor einer Weile hinzugefügt, nie gestartet"
        rowShortTonight = "Wenig Zeit? Filme unter 100 Minuten"
        rowPopularHousehold = "Beliebt in deinem Haushalt"
        rowDirectedBy = "Regie: %s"
        rowStarring = "Mit %s"
        rateTitle = "Bewerten"
        rateNotForMe = "Nicht meins"
        rateLike = "Gefällt mir"
        rateLove = "Liebe ich!"
        rateClear = "Bewertung entfernen"
        actionNotInterested = "Kein Interesse"
        rateSavedLike = "Danke! Du siehst mehr wie %s."
        rateSavedLove = "Geliebt! %s prägt deine Top-Tipps."
        rateSavedDislike = "Verstanden. Du siehst weniger wie %s."
        rateCleared = "Bewertung entfernt"
        rateFailed = "Konnte nicht speichern: %s"
        notInterestedFeedback = "%s wird nicht mehr empfohlen"
        settingsRecommendationsSection = "Empfehlungen"
        settingsPersonalRowOrderTitle = "Startseiten-Reihen nach meinem Verhalten sortieren"
        settingsPersonalRowOrderDesc = "Reihen, die du nutzt, rücken nach oben. Aus, wenn du in „Startseite anpassen“ eine eigene Reihenfolge festlegst."
        settingsResetTasteTitle = "Empfehlungen zurücksetzen"
        settingsResetTasteDesc = "Vergisst Bewertungen, „Kein Interesse“-Titel und Reihenverlauf dieses Profils."
        settingsResetTasteConfirm = "Zum Zurücksetzen erneut drücken."
        settingsResetTasteDone = "Empfehlungen zurückgesetzt."
        upcomingDateWithYearPattern = "d. MMM yyyy"
        statusNotReleasedYet = "Noch nicht erschienen"
        statusNotReleasedWithDate = "Noch nicht erschienen · %s"
        statusReleasesDate = "Erscheint %s"
        statusInTheaters = "Im Kino · Noch nicht im Streaming"
        statusInTheatersWithDate = "Im Kino · Streaming %s"
        statusSearchingForDownload = "Suche nach Download…"
        statusWaitingForApproval = "Wartet auf Genehmigung"
        statusWaitingApprovalWithDate = "Wartet auf Genehmigung · Erscheint %s"
        statusReadyToWatch = "Bereit zum Abspielen"
        statusReadyToWatch4k = "Bereit zum Abspielen (4K)"
        statusSomeEpisodesReady = "Einige Folgen bereit"
        statusPartiallyReady = "Teilweise bereit"
        statusDeclined = "Abgelehnt"
        statusAirsDate = "Ab %s"
        statusComingSoon = "Demnächst"
        statusRequestedWaitingRelease = "Angefragt · Wartet auf Release"
        statusRequestedWaitingStreaming = "Angefragt · Wartet auf Streaming"
        detailsTierSearching = "Suche %s"
        detailsRequestForRelease = "Für Release anfragen"
        detailsRequestMoreSeasons = "Weitere Staffeln anfragen"
        detailsRequestIntroUnreleased = "Noch nicht erschienen (%s). Jetzt anfragen, damit es bei Release automatisch hinzugefügt wird."
        detailsRequestIntroUnreleasedNoDate = "Dieser Titel ist noch nicht erschienen. Jetzt anfragen, damit er bei Release automatisch hinzugefügt wird."
        detailsRequestIntroTheaters = "Derzeit im Kino. Jetzt anfragen, damit er bei Streaming-Start automatisch hinzugefügt wird."
        detailsRequestSentUnreleased = "Angefragt! Wird automatisch hinzugefügt, sobald es erscheint."
        detailsAdvancedOptions = "Erweiterte Optionen"
        detailsHideAdvancedOptions = "Erweiterte Optionen ausblenden"
        detailsSelectAllMissing = "Nur fehlende"
        detailsSelectAllSeasons = "Alle Staffeln"
        detailsEpisodePressToRequest = "OK drücken zum Anfragen"
        detailsAlreadyRequestedAirs = "Bereits angefragt — ab %s"
        detailsAlreadyRequestedSoon = "Bereits angefragt — demnächst"
        requestsEmptyDownloading = "Derzeit wird nichts heruntergeladen."
        requestsEmptyPending = "Derzeit keine wartenden Anfragen."
        requestsEmptyAvailable = "Noch keine angefragten Titel bereit."
        requestsShowAll = "Alle Anfragen anzeigen"
        requestsOpenToWatch = "Öffnen & ansehen"
        requestsViewDetails = "Details anzeigen"
        searchMoviesAndShows = "Filme & Serien"
        searchNoResultsHint = "Versuche eine andere Schreibweise oder wähle oben eine Kategorie."
        searchClearText = "Suche löschen"
        profileSelectHint = "Wähle dein Profil aus, um zu starten"
        profileManageHint = "Wähle ein Profil aus, um Einstellungen, Sprache oder PIN zu ändern"
    }
    "ja" -> UiStrings(
        languageCode = "ja",
        navHome = "ホーム",
        navShows = "TV番組",
        navMovies = "映画",
        navCollections = "コレクション",
        navLiveTv = "ライブTV",
        navNewAndPopular = "新着・人気",
        navMyList = "マイリスト",
        navSearch = "検索",
        navRequests = "リクエスト",
        actionPlay = "再生",
        actionResume = "続きから再生",
        actionRequestHd = "HD リクエスト",
        actionRequest4k = "4K リクエスト",
        actionRequestMore = "リクエスト",
        actionTrailer = "予告編",
        actionMoreInfo = "詳細情報",
        actionMarkWatched = "視聴済みにする",
        actionMarkUnwatched = "未視聴にする",
        actionExternalPlayer = "外部プレイヤー",
        actionReportIssue = "問題を報告",
        actionCustomizeHome = "ホームをカスタマイズ",
        actionWatchTogether = "一緒に視聴",
        actionApprove = "承認",
        actionDecline = "却下",
        actionCancel = "キャンセル",
        labelExtras = "特典映像",
        labelVersions = "バージョン・エディション",
        labelChapters = "チャプター",
        labelKidsLocked = "リクエスト制限中 (キッズモード)",

        // Settings (0.7)
        navSettings = "設定",
        settingsTitle = "設定",
        settingsPlaybackSection = "再生",
        settingsMatchCapsTitle = "このテレビの性能に合わせる",
        settingsMatchCapsDesc = "このデバイス・テレビ・AVアンプで再生できないもの（SDR画面でのHDR、アンプなしのDTS、未対応のコーデックなど）はサーバーが変換します。検出後に再生がおかしい場合のみオフにしてください。",
        settingsDetected = "検出結果",
        settingsPassthroughTitle = "オーディオパススルー",
        settingsPassthroughDesc = "Dolby・DTS音声を対応するAVアンプやサウンドバーへそのまま出力します。",
        settingsDownmixTitle = "ステレオダウンミックス",
        settingsDownmixDesc = "テレビのスピーカーや深夜の視聴向けに、サラウンドを2.0chにまとめます。",
        settingsFrameRateTitle = "フレームレートを合わせる",
        settingsAutoSkipIntroTitle = "オープニングを自動スキップ",
        settingsAutoSkipRecapTitle = "あらすじを自動スキップ",
        settingsAutoplayNextTitle = "次のエピソードを自動再生",
        settingsSubtitlesSection = "字幕",
        settingsSubtitleSize = "文字サイズ",
        settingsSubtitleColor = "文字色",
        settingsSubtitleBackground = "背景",
        settingsSubtitleEdge = "縁取り",
        settingsSubtitlePosition = "位置",
        settingsSubtitlePreview = "字幕はこのように表示されます。",
        settingsRemoteSection = "リモート操作",
        settingsRemoteTitle = "他のJellyfinアプリからの操作を許可",
        settingsRemoteDesc = "Web・スマートフォン・パソコンのJellyfinで「再生先」にこのテレビを表示し、一時停止・シーク・メッセージ送信をできるようにします。",
        settingsConnected = "サーバーに接続済み",
        settingsConnecting = "接続中...",
        settingsDisconnected = "未接続",
        settingsDiagnosticsSection = "ヘルプと診断",
        settingsSendLogsTitle = "ログをJellyfinサーバーに送信",
        settingsSendLogsDesc = "レポート（デバイス、再生対応状況、最近のアプリログ、直近のクラッシュ）をご自身のサーバーの「ダッシュボード > ログ」に保存します。サインイン用トークンは削除され、他の場所には送信されません。",
        settingsSendingLogs = "送信中...",
        settingsLogsSent = "サーバーに %s として保存しました",
        settingsLogsDisabled = "サーバーがアプリのログを受け付けていません。管理者が「ダッシュボード > 全般」で「クライアントログのアップロードを許可」をオンにできます。",
        settingsLogsFailed = "ログを送信できませんでした: %s",
        settingsCrashPending = "前回Lumenが予期せず終了しました。そのレポートも含まれます。",
        settingsServerSection = "サーバーとアカウント",
        settingsServerTitle = "サーバー接続",
        settingsServerDesc = "JellyfinとSeerrのアドレス、サインイン、Jellyfinのみモード。",
        settingsAboutSection = "このアプリについて",
        settingsVersion = "バージョン %s",
        optionOn = "オン",
        optionOff = "オフ",
        frameRateSeamless = "シームレスのみ",
        frameRateAlways = "常に",
        sizeSmall = "小",
        sizeMedium = "中",
        sizeLarge = "大",
        sizeExtraLarge = "特大",
        backgroundNone = "なし",
        backgroundLight = "薄め",
        backgroundMedium = "普通",
        backgroundSolid = "不透明",
        colorWhite = "白",
        colorYellow = "黄",
        colorCyan = "シアン",
        colorGreen = "緑",
        colorGrey = "ライトグレー",
        edgeOutline = "縁取り",
        edgeDropShadow = "ドロップシャドウ",
        edgeRaised = "浮き出し",
        edgeNone = "なし",
        positionBottom = "下",
        positionRaised = "やや上",
        positionHigh = "上",
        crashPromptTitle = "Lumenが予期せず終了しました",
        crashPromptBody = "問題を調べられるよう、Jellyfinサーバーにレポートを送信しますか？レポートはご自身のサーバーにのみ保存されます。",
        crashPromptSend = "レポートを送信",
        crashPromptDismiss = "今はしない",

        // Library browsing (0.7)
        libraryBrowseAll = "すべて見る",
        libraryAllMovies = "すべての映画",
        libraryAllShows = "すべてのTV番組",
        librarySort = "並べ替え",
        sortName = "名前順",
        sortDateAdded = "追加日",
        sortReleased = "公開日",
        sortRating = "評価",
        sortRandom = "ランダム",
        libraryFilterAll = "すべて",
        libraryFilterUnwatched = "未視聴",
        libraryFilterWatched = "視聴済み",
        libraryFilterFavorites = "お気に入り",
        libraryAllGenres = "すべてのジャンル",
        libraryGenre = "ジャンル",
        libraryTitleCount = "%d 作品",
        libraryEmpty = "条件に一致する作品はありません。",
        libraryJumpHint = "頭文字へ移動",

        // DVR (0.7)
        dvrRecord = "録画",
        dvrRecordSeries = "シリーズ録画",
        dvrCancelRecording = "録画をキャンセル",
        dvrCancelSeries = "シリーズ録画をキャンセル",
        dvrScheduled = "録画予約",
        dvrNoneScheduled = "録画予約はありません",
        dvrRecordingSet = "録画を予約しました",
        dvrSeriesSet = "シリーズ録画を予約しました",
        dvrCancelled = "録画をキャンセルしました",
        dvrFailed = "録画を変更できませんでした: %s",
        dvrRecordingBadge = "録画",
        dvrWatchLive = "ライブで視聴",
        dvrProgramOptions = "番組オプション"
    ).apply {
        // Common (0.8)
        commonRetry = "再試行"
        commonGoBack = "戻る"
        commonBack = "戻る"
        commonClose = "閉じる"
        commonRefresh = "更新"
        commonSave = "保存"
        commonSending = "送信中..."
        commonActive = "使用中"
        commonDefault = "既定"
        commonMovie = "映画"
        commonSeries = "シリーズ"
        commonTvSeries = "TVシリーズ"
        commonInLibrary = "ライブラリにあり"
        commonDownloading = "ダウンロード中"
        commonRequested = "リクエスト済み"
        commonMatchPercent = "マッチ度%d%%"
        commonMinutesShort = "%d分"
        commonUnknownError = "不明なエラー"
        commonError = "エラー"
        commonNoActiveProfile = "アクティブなプロフィールが選択されていません。"
        libraryLoadFailed = "ライブラリを読み込めませんでした"
        watchedUpdateFailed = "視聴状態を更新できませんでした: %s"
        myListUpdateFailed = "マイリストを更新できませんでした: %s"
        requestNeedsSeerr = "リクエストを送信するには、サーバー設定でSeerrに接続してください。"
        requestsLockedKids = "このプロフィールはキッズモードのため、リクエストが制限されています。"
        requestFailed = "リクエストに失敗しました: %s"
        requestedTitleFeedback = "「%s」をリクエストしました"
        requestedTitleQualityFeedback = "「%1\$s」をリクエストしました（%2\$s）"
        requestedMissingOne = "未所持の1作品をリクエストしました"
        requestedMissingMany = "未所持の%d作品をリクエストしました"
        requestedMissingInOne = "%sの未所持の1作品をリクエストしました"
        requestedMissingInMany = "未所持の%1\$d作品をリクエストしました（%2\$s）"
        requestsSubmitFailed = "リクエストを送信できませんでした"

        // Details screen (0.8)
        detailsTitleNotFound = "作品が見つかりません"
        detailsSeasonsEpisodes = "シーズンとエピソード"
        detailsPartOf = "%s の一部"
        detailsRequestMissing = "未所持をリクエスト (%d)"
        detailsMoreLikeThis = "似た作品"
        detailsTrailersMore = "予告編など"
        detailsCast = "キャスト"
        detailsPlayTrailer = "予告編を再生"
        detailsPlayExtra = "特典映像を再生"
        detailsRequest4kMore = "4K・追加をリクエスト"
        detailsRequestHd4k = "HD・4Kをリクエスト"
        detailsInMyList = "マイリスト登録済み"
        detailsReminderSet = "リマインダー設定済み"
        detailsRemindMe = "リマインド"
        detailsRemoveProgress = "視聴位置を削除"
        detailsCancelRequest = "リクエストを取り消す"
        detailsTierAvailable = "%s 視聴可能"
        detailsTierPartial = "%s 一部のみ"
        detailsTierDownloading = "%s ダウンロード中"
        detailsTierRequested = "%s リクエスト済み"
        detailsTierNotInLibrary = "%s ライブラリになし"
        detailsNotOnServer = "サーバーになし"
        detailsRequestTitle = "「%s」をリクエスト"
        detailsRequestIntro = "画質、Radarr/Sonarrサーバー、プロファイル、ルートフォルダーを選択:"
        detailsQualityHd = "HD (1080p)"
        detailsQuality4k = "4K Ultra HD (2160p)"
        detailsAlreadyInLibrary = "ライブラリに追加済み"
        detailsAlreadyRequested = "リクエスト済み"
        detailsStandardProfile = "標準のRadarr / Sonarrプロファイル"
        details4kProfile = "4K用Radarr / Sonarrプロファイル"
        detailsLoadingProfiles = "Radarr / Sonarrのプロファイルを読み込み中..."
        detailsSelectSeasons = "シーズンを選択（%d件選択中）:"
        detailsSendRequest = "リクエストを送信"
        detailsServer = "サーバー"
        detailsQualityProfile = "画質プロファイル"
        detailsRootFolder = "ルートフォルダー"
        detailsIssueHint = "再生や字幕の問題を入力（任意）"
        detailsReporting = "報告中..."
        detailsSubmitIssue = "問題を送信"
        detailsLoadFailed = "詳細を読み込めませんでした"
        detailsBlockedForProfile = "このタイトルはこのプロフィールでは視聴できません。"
        detailsRequestSent = "Seerrにリクエストを送信しました！"
        detailsRequestCancelled = "リクエストをキャンセルしました"
        detailsCancelFailed = "キャンセルできませんでした: %s"
        detailsIssueNeedsSeerr = "問題の報告にはSeerrが必要です。"
        detailsIssueReported = "Seerrに問題を報告しました"
        detailsIssueFailed = "問題を報告できませんでした: %s"
        detailsMarkedWatched = "視聴済みにしました"
        detailsMarkedUnwatched = "未視聴にしました"
        detailsOpeningExternalPlayer = "外部プレイヤーを起動しています..."
        detailsNoExternalPlayer = "対応する外部動画プレイヤーがインストールされていません"
        detailsExternalPlayerFailed = "外部プレイヤーでエラーが発生しました: %s"
        detailsAddedToMyList = "マイリストに追加しました"
        detailsRemovedFromMyList = "マイリストから削除しました"
        detailsReminderAdded = "公開時のリマインダーを設定しました"
        detailsReminderRemoved = "リマインダーを解除しました"
        detailsRemovedFromContinue = "「続きを観る」から削除しました"
        issueVideo = "映像の問題"
        issueAudio = "音ズレ・音声なし"
        issueSubtitle = "字幕"
        issueOther = "その他"

        // Home screen (0.8)
        homeProfileFallback = "プロフィール"
        homeLoadingHub = "%s スタイルのホームを読み込み中…"
        homeMyListEmpty = "マイリストは空です"
        homeMyListEmptyHint = "トップのバナーや詳細画面から映画・番組を追加すると、ここに表示されます。"
        homeNoTitlesMatch = "「%s」に一致する作品はありません"
        homeNoTitlesMatchHint = "「すべて」に戻すか、別のジャンルを選んでください。"
        homeNothingYet = "まだ表示する作品がありません"
        homeNothingYetHint = "ライブラリから作品を取得できませんでした。メニューの「更新」で再試行してください。"
        homeAppearance = "外観"
        homeUpdate = "アップデート"
        homeAppUpdate = "アプリを更新"
        homeServers = "サーバー"
        homeFilterWatchNow = "今すぐ視聴"
        homeFilterRequestable = "リクエスト可能"
        homeJellyfinOnlyMode = "Jellyfinのみモード"
        homeKidsModeActive = "キッズモード中"
        homeSyncPlayChip = "SyncPlay: %s"
        homeRequestedDownloading = "リクエスト済み・ダウンロード中"
        homeAvailableToRequest = "リクエスト可能"
        homeRemoveFromMyList = "マイリストから削除"
        homeAddToMyList = "マイリストに追加"
        homeDetailsCastTrailers = "詳細・キャスト・予告編"
        homeRemoveFromContinue = "「続きを観る」から削除"
        homeNoCollections = "Jellyfinのコレクションが見つかりません"
        homeNoCollectionsHint = "Jellyfinでコレクション（BoxSet）を作成すると、ここでシリーズ作品を閲覧し、未所持の続編を追加できます。"
        homeCollectionsSubtitle = "Jellyfinのコレクションを閲覧し、各シリーズの未所持作品を見つけましょう。"
        homeCollectionEmpty = "このコレクションに作品はありません。"
        homeMissingFromLibrary = "ライブラリに未追加"
        homeDetails = "詳細"
        homeJustArrived = "新着 • %s"
        homeJustArrivedBody = "Seerrでリクエストした作品のダウンロードが完了し、視聴できるようになりました。"
        homeDismiss = "閉じる"
        homeLoadFailed = "カタログを読み込めませんでした"
        homePresetSwitched = "UIプリセットを%sに切り替えました"
        homeLayoutSaved = "ホームのレイアウトを保存しました"
        homeMarkedWatched = "「%s」を視聴済みにしました"
        homeMarkedUnwatched = "「%s」を未視聴にしました"
        homeAddedToMyList = "「%s」をマイリストに追加しました"
        homeRemovedFromMyList = "「%s」をマイリストから削除しました"
        homeContinueRemoveFailed = "「続きを観る」から削除できませんでした: %s"
        genreAll = "すべてのジャンル"
        genreAction = "アクション"
        genreComedy = "コメディ"
        genreSciFi = "SF"
        genreHorrorMystery = "ホラー・ミステリー"
        genreDrama = "ドラマ"
        genreCrime = "犯罪"
        genreThriller = "スリラー"
        genreDocumentary = "ドキュメンタリー"
        genreAnimation = "アニメーション"
        genreFamily = "ファミリー"
        genreFantasy = "ファンタジー"
        genreRomance = "ロマンス"
        genreReality = "リアリティ番組"
        genreKids = "キッズ"
        genreHistory = "歴史・戦争"
        genreMusic = "音楽"
        actionPlayMovie = "映画を再生"
        actionPlayShow = "番組を再生"
        homeCategories = "カテゴリ"
        homeCategoriesTitle = "カテゴリから探す"
        homeContinueWatchingFor = "%sさんの続きを観る"
        badgeRecentlyAdded = "新着"
        badgeNewSeason = "新シーズン"
        badgeNewEpisode = "新エピソード"
        upcomingTonight = "今夜"
        upcomingToday = "今日"
        upcomingTomorrow = "明日"
        upcomingInDays = "%d日後"
        upcomingDatePattern = "M月d日"
        upcomingNowInLibrary = "ライブラリに追加済み"
        upcomingDigital = "デジタル配信"
        upcomingDisc = "DVD / Blu-ray"
        collectionOwnedOfTotal = "ライブラリに%1\$d / %2\$d作品"
        collectionOwnedCount = "ライブラリに%d作品"

        // Live TV guide (0.8)
        liveNoChannels = "ライブTVのチャンネルが見つかりません"
        liveNoChannelsHint = "Jellyfinのダッシュボード → ライブTVで、IPTV / HDHomeRunチューナーとXMLTV番組表を設定してください。"
        liveGuideTitle = "ライブTV・録画ガイド"
        liveChannelCount = "%d チャンネル視聴可能 • チャンネルを選ぶとライブで視聴できます。"
        liveStream = "ライブ配信"
        liveOnNow = "放送中 • %s"
        liveUpNext = "次の番組"
        liveTuneIn = "視聴する"
        liveDvrRecordings = "録画番組"

        // Customize Home dialog (0.8)
        customizeTitle = "ホームのカスタマイズ • %s"
        customizePinLibraries = "Jellyfinライブラリをホームの列に固定"
        customizeStartupTab = "起動時のタブ"
        customizeHideReorder = "ホームの列を非表示・並べ替え"
        customizeShow = "表示"
        customizeHide = "非表示"
        customizeUp = "上へ"
        customizeDown = "下へ"
        customizeSave = "レイアウトを保存"

        // SyncPlay dialog (0.8)
        syncPlayTitle = "SyncPlay • 一緒に視聴"
        syncPlayDefaultRoom = "映画ナイト"
        syncPlayActiveRoom = "参加中のルーム: %s"
        syncPlayViewers = "視聴者 %1\$d 人 • %2\$s"
        syncPlayLeave = "ルームを退出"
        syncPlayNewName = "新しいウォッチパーティー名"
        syncPlayCreate = "ウォッチパーティーを作成"
        syncPlayRooms = "Jellyfinの開催中SyncPlayルーム"
        syncPlayNoRooms = "開催中のルームはまだありません。上で作成して再生を始めましょう！"
        syncPlayParticipants = "参加者 %1\$d 人 • %2\$s"
        syncPlayJoin = "参加"
        syncPlayStarted = "SyncPlayルームを作成しました: %s"
        syncPlayUnavailable = "SyncPlayを利用できません: %s"
        syncPlayCheckJellyfin = "Jellyfinを確認してください"
        syncPlayJoined = "SyncPlayに参加しました: %s"
        syncPlayRoomFallback = "ルーム"
        syncPlayJoinFailed = "SyncPlayに参加できませんでした: %s"
        syncPlayLeft = "SyncPlayルームを退出しました"
        syncPlayLeaveFailed = "SyncPlayから退出できませんでした: %s"
        syncPlayGroupFallback = "ウォッチパーティー"
        syncPlayNoticeLeft = "ウォッチパーティーから退出しました"
        syncPlayNoticeAccessDenied = "グループ内にこのタイトルにアクセスできない人がいます"
        syncPlayNoticeUserJoined = "%sがウォッチパーティーに参加しました"
        syncPlayNoticeUserLeft = "%sがウォッチパーティーから退出しました"
        syncPlayNoticeWaiting = "全員の準備が整うのを待っています..."
        syncPlayStatePlaying = "再生中"
        syncPlayStatePaused = "一時停止中"
        syncPlayStateIdle = "待機中"
        syncPlayStateWaiting = "準備待ち"

        // App update dialog (0.8)
        updateAvailable = "Lumen %s が利用可能です"
        updateReleaseLink = "GitHubリリース: %s"
        updateDownloadAndInstall = "ダウンロードしてインストール"
        updateInstallNow = "アップデートをインストール"
        updateAllowPermission = "許可してインストール"
        updateRetry = "再ダウンロード"
        updateDownloading = "アップデートをダウンロード中…"
        updateDownloadingPercent = "ダウンロード中… %1\$d%% (%2\$s / %3\$s)"
        updatePermissionHint = "テレビの設定でLumenの「不明なアプリのインストール」を許可してから、この画面に戻ってください。"
        updateReadyHint = "ダウンロード完了。インストーラーが開かない場合は「アップデートをインストール」を押してください。"
        updateFailedPrefix = "アップデートに失敗しました: %s"
        updateDownloadFailed = "ダウンロードに失敗しました"
        updateInstallerUnavailable = "Androidのパッケージインストーラーを開けませんでした。"
        updateAutoToggleLabel = "起動時に自動アップデート"
        updateAutoToggleDesc = "新しいバージョンを自動でダウンロードしてインストールを確認します"
        updateLater = "あとで"
        settingsUpdatesSection = "アプリのアップデート"
        settingsAutoUpdateTitle = "自動アップデート"
        settingsAutoUpdateDesc = "Lumenの起動時に新しいバージョンを自動でダウンロードし、インストール案内を表示します"
        settingsCheckUpdatesTitle = "アップデートを確認"
        settingsCheckUpdatesDesc = "現在のバージョン: %s · OKを押して確認"
        settingsCheckingUpdates = "アップデートを確認中…"
        settingsUpdateUpToDate = "最新バージョンです (%s)"
        settingsUpdateFound = "Lumen %s が利用可能 · OKを押して更新"
        settingsUpdateCheckFailed = "アップデートを確認できませんでした"

        // Player (0.8)
        playerSubtitleSyncHud = "字幕のタイミング: %s"
        playerSkippedRecapUndo = "あらすじをスキップ • 元に戻す"
        playerSkippedIntroUndo = "オープニングをスキップ • 元に戻す"
        playerSkipRecap = "あらすじをスキップ"
        playerSkipIntro = "オープニングをスキップ"
        playerNextEpisode = "次のエピソード"
        playerPause = "一時停止"
        playerBack10 = "10秒戻す"
        playerForward10 = "10秒進む"
        playerEpisodes = "エピソード"
        playerAudioSubtitles = "音声と字幕"
        playerCaptions = "字幕"
        playerAudio = "音声"
        playerChapters = "チャプター"
        playerCaptionStyle = "字幕スタイル"
        playerNoSubtitles = "字幕トラックがありません"
        playerNoAudioTracks = "デフォルト音声トラック"
        playerPlaybackSettings = "再生設定"
        playerVideoStream = "映像ストリーム"
        playerAudioInfo = "音声: %s"
        playerQualityInfo = "画質: %1\$s • %2\$s"
        playerNextIn = "%d秒後に次のエピソード"
        playerUpNext = "次に再生"
        playerPlayNow = "今すぐ再生"
        playerWatchCredits = "エンドロールを見る"
        playerLive = "ライブ"
        playerSeekPreview = "シークプレビュー"
        playerSelectEpisode = "再生するエピソードを選択"
        playerNotOnJellyfin = "Jellyfinにありません"
        playerNowPlaying = "再生中"
        playerChaptersCount = "チャプター (%d)"
        playerAudioTracks = "音声トラック"
        playerAudioTrackN = "音声 %d"
        playerSubtitleTrackN = "字幕 %d"
        playerRemoteSubtitleFallback = "字幕 %s"
        playerChapterN = "チャプター %d"
        playerTrailerResolveFailed = "予告編のストリームを取得できませんでした"
        playerInvalidItem = "メディアIDが無効です"
        playerNoProfile = "アクティブなJellyfinプロフィールがありません"
        playerInitFailed = "再生を開始できませんでした"
        playerTranscodeFallback = "ダイレクト再生に対応していないため、HLSトランスコードに切り替えました（%s）"
        playerStreamError = "ストリームの再生エラー"
        playerPlaybackError = "再生エラー: %s"
        playerErrorSignInAgain = "このタイトルを再生するには、タイトルがあるサーバーに再度サインインしてください"
        playerErrorNoEpisodes = "%sに再生できるエピソードが見つかりません"
        playerErrorNoSources = "Jellyfinから再生可能なメディアソースが返されませんでした"
        playerErrorNotSignedIn = "そのサーバーにサインインしていません"
        playerNoRemoteSubtitles = "%sのオンライン字幕が見つかりません"
        playerSubtitleSearchFailed = "字幕の検索に失敗しました: %s"
        playerSubtitleDownloaded = "字幕をダウンロードしました。トラックを再読み込みしています…"
        playerSubtitleDownloadFailed = "ダウンロードに失敗しました: %s"
        playerSubtitleDownloads = "%d回ダウンロード"
        playerChannelBanner = "CH %1\$s · %2\$s"
        playerOpenWithExternal = "外部プレイヤーで開く"
        playerAssEngine = "ASS / SSA字幕エンジン"
        playerAssTrackN = "ASSトラック #%s"
        playerSubtitleSync = "字幕のタイミング (%s)"
        playerSubtitleSyncBitmap = "テキスト字幕のみ対応 — 画像字幕（PGS/VobSub）はずらせません。"
        playerSearchSubtitles = "字幕を検索・ダウンロード"
        playerSearching = "検索中…"
        playerSpeed = "再生速度"
        playerVideoQuality = "画質"
        playerAudioRouting = "ホームシアターと音声出力"
        playerPassthrough = "オーディオパススルー (HDMI / Atmos / DTS)"
        playerDownmix = "ステレオ2.0ダウンミックス (夜間 / サウンドバー)"
        playerAutomation = "自動化と表示"
        playerSubtitleSize = "字幕サイズ"
        playerSubtitleBackground = "字幕の背景"
        playerStreamInfo = "ストリーム情報を表示"
        qualityAuto = "自動 (ダイレクト再生)"
        assStyled = "スタイル付き (ASS)"
        assBurnIn = "サーバーで焼き込み"
        assPlain = "プレーンテキスト"

        // Profiles (0.8)
        profileDone = "完了"
        profileManage = "プロフィールの管理"
        profileWhoIsWatching = "視聴するのは誰ですか？"
        profileSignInPassword = "パスワードでサインイン"
        profileQuickConnect = "クイックコネクト"
        profileQuickConnectHint = "スマートフォンかパソコンでJellyfinまたはSeerrを開き、クイックコネクトでこのコードを入力してください:"
        profileWaitingApproval = "承認を待っています…"
        profileDetectedAccounts = "検出されたJellyfinアカウント:"
        profileUsername = "Jellyfinのユーザー名"
        profilePassword = "パスワード"
        profileSigningIn = "サインイン中..."
        profileSignIn = "サインイン"
        profileUseQuickConnect = "クイックコネクトを使う"
        profileUsePassword = "パスワードを使う"
        profileEnterPin = "%s のPINを入力"
        profileSettingsTitle = "プロフィール設定 • %s"
        profileTabAppearance = "外観と言語"
        profileTabTheater = "ホームシアター"
        profileTabKids = "キッズとPIN"
        profileUiPreset = "UIプリセット"
        profileAppLanguage = "アプリの表示言語"
        profileMetadataLanguage = "メタデータ / Seerrの言語"
        profileAutoplayPreviews = "閲覧中にプレビューを自動再生"
        profilePassthrough = "HDMIオーディオパススルー (TrueHD / DTS-HD / EAC3)"
        profileDownmix = "ステレオダウンミックス (テレビのスピーカー / ナイトモード)"
        profileAssSubtitles = "ASS / SSAアニメ字幕"
        profilePreferredLanguage = "優先する音声・字幕の言語"
        profileAudioChip = "音声: %s"
        profileSubtitleChip = "字幕: %s"
        profileKidsMode = "キッズプロフィール (ペアレンタルフィルター)"
        profileAllowKidsRequests = "キッズモードでSeerrのリクエストを許可"
        profileMaxRating = "許可する最大レーティング"
        ratingAll = "全年齢 (制限なし)"
        ratingTeen = "ティーン (PG-13 / TV-14)"
        ratingFamily = "ファミリー (PG / TV-PG)"
        ratingKids = "子ども向けのみ (G / TV-Y)"
        profilePinLocked = "プロフィールPIN (ロック中)"
        profileSetPin = "4桁のプロフィールPINを設定"
        profilePinNewPlaceholder = "•••• (新しい4桁を入力)"
        profilePinPlaceholder = "4桁 (任意)"
        profileRemovePin = "PINを削除"
        profilePinInvalid = "PINは4桁の数字で入力してください。"
        profileConfirmDelete = "削除を確定"
        profileDelete = "プロフィールを削除"
        profileEdit = "プロフィールを編集"
        profilePinProtected = "PINで保護"
        profileAdd = "プロフィールを追加"
        profilePinIncorrect = "PINが正しくありません。もう一度お試しください。"
        profilePinLockedOut = "誤った入力が多すぎます。%d秒後にもう一度お試しください。"
        profileInvalidCredentials = "Jellyfinのユーザー名またはパスワードが正しくありません。"
        profileSignInForbidden = "サインインが拒否されました (HTTP 403)。アカウントの権限を確認してください。"
        profileSignInFailed = "サインインに失敗しました"
        profileQuickConnectDisabled = "このサーバーではクイックコネクトが有効になっていません。下のパスワードでサインインしてください。"
        profileQuickConnectExpired = "クイックコネクトのコードの有効期限が切れたか、サーバーが応答しなくなりました。パスワードでサインインするか、クイックコネクトに戻って新しいコードを取得してください。"

        // UI presets (0.8)
        presetPickerTitle = "外観とUIプリセット"
        presetPickerSubtitle = "%s のレイアウトと外観をカスタマイズ"
        presetNetflixDesc = "上部のタブ • 大きなビルボード • トップ10の数字 • クリムゾンのアクセント"
        presetAppleTvDesc = "フローティングのガラスバー • 全面表示の大きなヒーロー • 16:9ワイドカード"
        presetDisneyDesc = "上部ヘッダーバー • ミッドナイトネイビーの背景 • エレクトリックブルーの光"

        // Requests screen (0.8)
        requestsTitle = "リクエストとダウンロード"
        requestsSubtitle = "リクエストした映画や番組の状況 • 自動更新"
        requestsSubtitleJellyfinOnly = "リクエストは未設定です • 設定でサーバーを接続してください"
        requestsSeerrNotConnected = "リクエスト機能は未設定です"
        requestsSeerrNotConnectedHint = "新しい映画や番組をリクエストするには、管理者にサーバー設定でSeerrの接続を依頼してください。"
        requestsEmpty = "まだリクエストはありません — 映画や番組を検索してリクエストできます。"
        requestsRequestedBy = "%1\$s がリクエスト • %2\$s"
        requestsFilterAvailable = "視聴可能"
        requestsLoadFailed = "リクエストを読み込めませんでした"
        requestsApproved = "「%s」を承認しました"
        requestsDeclined = "「%s」を却下しました"
        requestsApproveFailed = "承認できませんでした"
        requestsDeclineFailed = "却下できませんでした"

        // Search screen (0.8)
        searchVoicePrompt = "映画、TV番組、俳優を検索"
        searchPlaceholderSeerr = "映画、TV番組、俳優を検索..."
        searchPlaceholderLibrary = "映画、TV番組、俳優を検索..."
        searchVoice = "音声検索"
        searchFilmography = "出演作品 • %s"
        searchGenreHeader = "ジャンル • %s"
        searchClear = "クリア"
        searchTopSearches = "人気の検索"
        searchTypeHint = "映画、TV番組、俳優の名前を入力して検索します。"
        searchNoMatches = "一致する作品が見つかりません。"
        searchNoResults = "「%s」の検索結果はありません"
        searchPeople = "人物"
        searchFilmographyFallback = "出演作品"

        // Setup screen (0.8)
        setupTitle = "サーバーの設定"
        setupUpdateReady = "アップデート %s の準備完了"
        setupIntro = "Jellyfinサーバー（任意でSeerr v3+のリクエストサーバー）を追加します。外出先ではローカルLANのURLからリモートURLに自動で切り替わります。"
        setupJellyfinUrl = "JellyfinサーバーのURL (メイン / リモート)"
        setupJellyfinUrlPlaceholder = "https://jellyfin.example.com または http://192.168.1.100:8096"
        setupJellyfinLocalUrl = "JellyfinのローカルLAN URL (任意・フェイルオーバー用)"
        setupJellyfinOnlyDesc = "Seerr/Jellyseerrを使わず、Jellyfinライブラリを直接閲覧します"
        setupSeerrUrl = "Seerr v3+ / JellyseerrのURL (メイン / リモート)"
        setupSeerrLocalUrl = "SeerrのローカルLAN URL (任意・フェイルオーバー用)"
        setupSeerrApiKey = "SeerrのAPIキー (任意 — Seerrの設定から取得)"
        setupSeerrApiKeyPlaceholder = "空欄にするとJellyfinアカウントで自動サインインします"
        setupSelfSigned = "自己署名のHTTPS証明書を信頼"
        setupSelfSignedDesc = "ローカルCA証明書を使う自宅サーバーのリバースプロキシ向け"
        setupConnect = "接続して続行"
        setupDiscovery = "LAN自動検出"
        setupDiscoveryScanning = "UDP 7359でJellyfinサーバーを検索中…"
        setupDiscoveryNone = "まだサーバーが見つかっていません。「スキャン」を押してLANを検索してください。"
        setupCompanion = "スマートフォンで設定"
        setupCompanionHint = "リモコンでURLを入力するのは面倒？同じWi-Fiのスマートフォンでスキャンすれば、URLを直接貼り付けられます:"
        setupCompanionQr = "設定用QRコード"
        setupCompanionOffline = "スマートフォンからの設定を始めるには、テレビをWi-Fiまたは有線LANに接続してください。"
        setupScanNetwork = "ネットワークをスキャン"
        setupScanning = "スキャン中…"
        setupScan = "スキャン"
        setupCompanionReceived = "スマートフォンから設定を受信しました。接続の準備ができました。"
        setupJellyfinOnlyEnabled = "Jellyfinのみモードを有効にしました（Seerrのリクエストは任意）"
        setupFoundServers = "ネットワーク上で%d台のJellyfinサーバーが見つかりました。"
        setupSelectedServer = "%1\$s（%2\$s）を選択しました"
        setupNeedJellyfinUrl = "JellyfinのURLを入力するか、検出されたサーバーを選択してください。"
        setupNeedSeerrUrl = "SeerrのURLを入力するか、Jellyfinのみモードを有効にしてください。"
        setupTesting = "サーバー接続をテストしています..."
        setupConnected = "%1\$s（%2\$s）に接続しました"
        setupConnectionFailed = "接続に失敗しました: %s"
        setupCheckUrls = "URLとネットワークを確認してください"

        // Hero banner & cards (0.8)
        heroFilm = "映画"
        heroTop10RankMovies = "今日の映画 %d 位"
        heroTop10RankShows = "今日の番組 %d 位"
        heroSeries = "シリーズ"
        heroFeaturedFilm = "注目の映画"
        heroFeaturedSeries = "注目のシリーズ"
        heroViewProgress = "進捗を見る"
        heroTogglePreviewAudio = "プレビュー音声のオン/オフ"
        cardDownloading = "ダウンロード中..."
        cardPartial = "一部のみ"
        cardBadgePlay = "再生"
        cardBadgeRequest = "+ リクエスト"
        cardCollection = "コレクション"
        cardTopRank = "トップ%d"
        cardHoldOk = "OK長押し"
        profileMenuSwitchProfile = "プロフィールを切り替え"
        homeFilterAllTitles = "すべての作品"
        cardTimeLeft = "残り%s"
        librarySortFilter = "並べ替えと絞り込み"
        librarySortBy = "並べ替え"
        libraryShow = "表示"
        detailsMore = "その他"
        detailsTabEpisodes = "エピソード"
        detailsTabCollection = "コレクション"
        profileParentPinName = "保護者のプロフィール"
        serversSection = "その他のサーバー"
        serversAddTitle = "サーバーを追加"
        serversAddDesc = "友だちのJellyfinライブラリをホーム、検索、ライブラリにまとめて表示します。リクエスト、ライブTV、一緒に視聴は自分のサーバーのままです。"
        serverStatusOnline = "%sとしてサインイン中"
        serverStatusOffline = "現在このサーバーに接続できません。復旧するまでこのサーバーの作品は非表示になります。"
        serverStatusAuth = "このサーバーからサインアウトされました。選択して再度サインインしてください。"
        serverStatusNotSignedIn = "このプロフィールはここにサインインしていません。選択してサインインしてください。"
        serverBitrateTitle = "%sのストリーミング画質上限"
        serverBitrateNoLimit = "制限なし"
        serverRemove = "%sを削除"
        serverRemoveDesc = "すべてのプロフィールで、このテレビからこのサーバーの作品が表示されなくなります。サーバー上のデータは削除されません。"
        serverRemoveConfirm = "もう一度選択すると%sを削除します"
        serverSignIn = "サインイン"
        serverSignInAgain = "再度サインイン"
        serverReSignInTitle = "%sに再度サインイン"
        serverReSignInBody = "このサーバーは保存されたサインイン情報を受け付けなくなりました (パスワードが変更された可能性があります)。再度サインインするまで、このサーバーの作品は非表示になります。その他の機能は引き続き使えます。"
        serverReSignInLater = "後で"
        addServerIntro = "もう一つのJellyfinサーバーのアドレスを入力してください。同じネットワーク上にある場合は一覧から選択できます。サインインは次のステップで行います。"
        addServerAddress = "サーバーのアドレス"
        addServerLocalAddress = "このネットワーク上のアドレス (任意)"
        addServerTrustSelfSigned = "このサーバーの自己署名証明書を信頼"
        addServerContinue = "続行"
        addServerChecking = "確認中..."
        addServerPhoneHint = "またはスマートフォンでアドレスを入力: 同じWi-Fiに接続した状態でコードをスキャンしてください。"
        addServerSignInTitle = "%sにサインイン"
        addServerSignInHint = "このプロフィールのユーザー名が入力済みです。このサーバーのアカウントのパスワードを入力してください。保存されるのはサインイントークンのみで、パスワードは保存されません。"
        addServerUsername = "ユーザー名"
        addServerPassword = "パスワード"
        addServerSigningIn = "サインイン中..."
        addServerUseQuickConnect = "クイックコネクトを使う"
        addServerUsePassword = "パスワードを使う"
        addServerQuickConnectHint = "%sにサインイン済みのデバイスでクイックコネクトを開き、このコードを入力してください:"
        addServerQuickConnectWaiting = "承認を待っています..."
        addServerSyncing = "サインインしました。%sのライブラリを追加中..."
        addServerErrorUsername = "ユーザー名を入力してください。"
        addServerErrorCredentials = "%sとしてサインインできませんでした。パスワードを確認するか、別のユーザー名を試すか、クイックコネクトを使ってください。"
        addServerErrorQuickConnect = "このサーバーではクイックコネクトを利用できません。パスワードでサインインしてください。"
        addServerErrorQuickConnectExpired = "クイックコネクトのコードが時間内に承認されませんでした。もう一度試すか、パスワードを使ってください。"
        homeServerOffline = "%sはオフラインです。それ以外の作品を表示しています。"
        homeServerNeedsSignIn = "%sは再度サインインが必要です (設定 > その他のサーバー)。"
        homeNothingForProfileHint = "このプロフィールで視聴できる作品はありません。年齢区分のない作品はキッズ・制限付きプロフィールでは表示されません。"
        playerBurnInBadge = "焼き込み"
        playerForcedBadge = "強制"
        playerBitmapBurnInSection = "画像字幕（サーバー焼き込み）"
        playerAudioSync = "音声同期 (%s)"
        playerAudioSyncHud = "音声同期: %s"
        playerAudioSyncHint = "PCMデコード音声に適用されます（HDMIパススルー時は無効）。"
        playerAspectRatio = "アスペクト比 / ズーム"
        resizeModeFit = "フィット"
        resizeModeFill = "画面に合わせる / クロップ"
        resizeModeStretch = "引き伸ばし"
        playerSleepTimer = "スリープタイマー"
        sleepTimerEndOfVideo = "動画の終了時"
        sleepTimerHudSet = "スリープタイマー設定: %s"
        sleepTimerHudCancelled = "スリープタイマー解除"
        sleepTimerHudTriggered = "スリープタイマー終了 — 一時停止しました"
        sleepTimerMinutesShort = "%d分"
        playerStillWatchingTitle = "視聴を続けますか？"
        playerStillWatchingBody = "次のエピソード: %s"
        playerStillWatchingContinue = "視聴を続ける"
        playerStillWatchingExit = "プレーヤーを終了"
        statsPlayMethod = "再生方式: %s"
        statsPlayMethodDirectPlay = "ダイレクト再生"
        statsPlayMethodDirectStream = "ダイレクトストリーム / リマックス"
        statsPlayMethodTranscode = "トランスコード"
        statsTranscodeReasons = "理由: %s"
        statsVideoLine = "映像: %s"
        statsAudioLine = "音声: %s"
        statsDecoderLine = "デコーダー: %s"
        statsBufferDroppedLine = "バッファ: %.1f秒 • ドロップ: %d"
        settingsSoftwareAudioTitle = "ソフトウェア音声デコード"
        settingsSoftwareAudioDesc = "FFmpegでAC3、E-AC3、DTS、TrueHDをローカルPCMデコードし、HDMIパススルーなしでも映像をダイレクト再生します。"
        settingsSubtitleModeTitle = "字幕モード"
        subtitleModeDefault = "デフォルト"
        subtitleModeSmart = "スマート"
        subtitleModeOnlyForced = "強制のみ"
        subtitleModeAlways = "常に表示"
        subtitleModeNone = "なし"
        settingsBingeLimitTitle = "「視聴を続けますか？」確認"
        settingsBingeLimitDesc = "連続自動再生がこの話数に達すると一時停止して確認します。"
        settingsBingeEpisodes = "%d話"
        settingsHomeBitrateTitle = "ホームサーバーのビットレート上限"
        // Phase 2
        rowNextUp = "次のエピソード"
        rowContinueWatching = "続きを観る"
        rowReadyToWatch = "視聴可能になりました • リマインダー"
        rowGemsForYou = "あなたにおすすめの隠れた名作"
        rowTodaysTopPicks = "今日のおすすめ"
        rowAwardWinningTv = "受賞歴のあるTV番組"
        rowTop10TvToday = "今日のTV番組トップ10"
        rowTop10MoviesToday = "今日の映画トップ10"
        rowTop10TvIn = "今日のTV番組トップ10（%s）"
        rowTop10MoviesIn = "今日の映画トップ10（%s）"
        rowBecauseYouWatched = "「%s」を観たあなたへ"
        rowBecauseYouWatchedGeneric = "視聴履歴からのおすすめ"
        rowSeasonalPicksGeneric = "季節のおすすめ"
        rowSeasonalRomance = "デートナイト＆ロマンス"
        rowSeasonalSummer = "夏の大ヒット作"
        rowSeasonalSpooky = "ハロウィンにおすすめ"
        rowSeasonalAutumn = "秋のくつろぎ＆感謝祭におすすめ"
        rowSeasonalHoliday = "ホリデーの定番"
        rowSeasonalChristmas = "クリスマス＆ホリデーの定番"
        rowSeasonalHolidayRomCom = "ホリデーコメディ＆ロマンス"
        rowSeasonalHolidayFamily = "家族みんなで楽しむホリデー名作"
        rowSeasonalNewYears = "新年に観たいおすすめ"
        rowSeasonalFreshStarts = "心温まるリフレッシュ作品"
        rowSeasonalWinter = "冬の夜＆雪山のスリラー"
        rowSeasonalAwards = "賞レース注目作"
        rowSeasonalValentines = "バレンタイン＆デートナイト"
        rowSeasonalRomComs = "ときめくラブコメディ"
        rowSeasonalStPatricks = "セント・パトリックス＆アイルランド作品"
        rowSeasonalEaster = "イースター＆春のおすすめ"
        rowSeasonalSpring = "春のほっこりおすすめ"
        rowSeasonalMothersDay = "母の日＆心温まる物語"
        rowSeasonalFathersDay = "父の日のおすすめ"
        rowSeasonalSummerEscapes = "ロードトリップ＆夏の冒険"
        rowSeasonalEarlyAutumn = "新学期＆秋のくつろぎ"
        rowSeasonalSpookyThrillers = "ホラー名作＆スリラー"
        rowSeasonalSpookyFamily = "家族で楽しむちょっぴりスリル"
        rowSeasonalFamilyComedies = "心温まるファミリーコメディ"
        rowSeasonalAcclaimed = "批評家から高評価の映画"
        rowNewOnDigital = "デジタル・配信の新作"
        rowRecentlyAdded = "最近追加された作品"
        rowNeedALaugh = "思いきり笑いたい？"
        rowAnimationCriticsLove = "批評家絶賛のアニメーション"
        rowBlockbusterMovies = "大ヒット映画"
        rowMovieComedies = "コメディ映画"
        rowMovieActionAdventure = "アクション・アドベンチャー映画"
        rowMovieHorror = "ホラー映画"
        rowMovieDrama = "ドラマ映画"
        rowMovieFamilyAnimation = "ファミリー向けアニメーション"
        rowMovieSciFi = "SF映画"
        rowAwardWinningTvDramas = "受賞歴のあるドラマシリーズ"
        rowThirtyMinuteHits = "時間がない？30分で観られる人気作"
        rowImaginativeTv = "想像力あふれるTV番組"
        rowFamiliarTvFavorites = "おなじみの人気TV番組"
        rowTvComedies = "コメディTV番組"
        rowNewOnLumen = "Lumenの新着"
        rowTvCrime = "犯罪ドラマ"
        rowAiringThisWeek = "今週放送の新エピソード"
        rowComingToStreamingDvd = "近日配信・DVD発売"
        rowComingSoonTv = "近日公開 • TV番組"
        rowWatchItAgain = "もう一度観る"
        rowLibraryMovies = "ライブラリの映画"
        rowLibraryShows = "ライブラリのTV番組"
        rowGenreInLibrary = "ライブラリ内 • %s"
        rowGenreTop10Movies = "%s 映画トップ10"
        rowGenreMoreMovies = "%s 映画をもっと見る"
        rowGenreTop10Tv = "%s TV番組トップ10"
        rowGenreMoreTv = "%s TV番組をもっと見る"
        rowTop10OnService = "%sのトップ10"
        rowTrendingNow = "いま話題"
        rowJustAddedToServer = "サーバーに追加されたばかり"
        rowSavedShows = "保存したTV番組"
        rowSavedMovies = "保存した映画"
        cardUpNext = "次へ"
        settingsMergeNextUpTitle = "次のエピソードを視聴中に統合"
        settingsMergeNextUpDesc = "別の「次のエピソード」行ではなく、視聴中のタイトルと一緒に次のエピソードを表示します。"
        actionLibraries = "ライブラリ"
        librariesDialogTitle = "ライブラリ一覧"
        librariesEmpty = "ビデオライブラリが見つかりません。"
        libraryFolderView = "フォルダ表示"
        libraryGridView = "すべてのタイトル"
        libraryFolderBadge = "フォルダ"
        playlistsSectionTitle = "プレイリスト"
        playlistsEmpty = "プレイリストはまだありません。"
        playlistItemCount = "%d件"
        playlistCreateNew = "新しいプレイリストを作成"
        playlistNameHint = "プレイリスト名"
        playlistAddedFeedback = "%sに追加しました"
        playlistCreatedFeedback = "プレイリスト「%s」を作成しました"
        playlistRemovedFeedback = "プレイリストから削除しました"
        actionAddToPlaylist = "プレイリストに追加"
        actionRemoveFromPlaylist = "プレイリストから削除"
        actionPlayAll = "すべて再生"
        actionShuffle = "シャッフル"
        playerQueuePosition = "キュー %s"
        playerPreviousTrack = "前へ"
        actionPlayFromBeginning = "最初から再生"
        actionMarkSeasonWatched = "シーズンを視聴済みにする"
        actionMarkSeasonUnwatched = "シーズンを未視聴にする"
        actionMediaInfo = "メディア情報"
        mediaInfoDialogTitle = "メディア情報"
        mediaInfoFile = "ファイル"
        mediaInfoContainer = "コンテナ"
        mediaInfoSize = "サイズ"
        mediaInfoBitrate = "ビットレート"
        mediaInfoStreams = "ストリーム"
        mediaInfoStreamVideo = "映像"
        mediaInfoStreamAudio = "音声"
        mediaInfoStreamSubtitle = "字幕"
        episodeCodeTitle = "S%1\$d E%2\$d · %3\$s"
        actionTrackPicker = "音声と字幕"
        trackPickerTitle = "音声と字幕を選択"
        trackPickerPlayWithSelection = "選択したトラックで再生"
        actionDeleteItem = "サーバーから削除"
        deleteConfirmTitle = "「%s」を削除しますか？"
        deleteConfirmBody = "Jellyfinサーバーからメディアファイルが完全に削除されます。この操作は元に戻せません。"
        deleteConfirmStep1 = "はい、削除を続行します"
        deleteConfirmStep2 = "完全削除を確定"
        deleteSuccessFeedback = "サーバーから削除しました"
        deleteFailed = "削除できませんでした"
        playlistAddFailed = "プレイリストに追加できませんでした"
        playlistCreateFailed = "プレイリストを作成できませんでした"
        playlistWrongServer = "このタイトルはプレイリストのあるサーバーにありません。"
        liveViewList = "リスト"
        liveViewGrid = "EPG番組表"
        liveFilterAll = "すべて"
        liveFilterFavorites = "お気に入り"
        liveFilterMovies = "映画"
        liveFilterSports = "スポーツ"
        liveFilterNews = "ニュース"
        liveFilterKids = "キッズ"
        liveFilterEmpty = "このフィルターに一致するチャンネルがありません"
        liveFavoriteAdd = "お気に入りチャンネルに追加"
        liveFavoriteRemove = "お気に入りから削除"
        liveGridEarlier = "前へ"
        liveGridNow = "現在"
        liveGridLater = "次へ"
        liveNoProgramData = "番組情報なし"
        dvrPrePadding = "開始前マージン"
        dvrPostPadding = "終了後マージン"
        dvrPaddingMinutes = "%d分"
        dvrRecordNewOnly = "新着エピソードのみ"
        dvrRecordAnyChannel = "どのチャンネルでも録画"
        playerChannels = "チャンネル"
        playerChannelsTitle = "ライブチャンネル"
        playerCinemaIntroBadge = "シネマイントロ"
        playerSkipCinemaIntro = "イントロをスキップ"
        settingsLivingRoomSection = "リビングルーム"
        settingsScreensaverTitle = "OLEDスクリーンセーバー"
        settingsScreensaverMinutes = "%d分"
        settingsCinemaIntrosTitle = "シネマイントロ"
        settingsCinemaIntrosDesc = "映画を最初から再生する前にJellyfinのプレロール映像を再生します。"
        settingsThemeSongsTitle = "テーマ曲"
        settingsThemeSongsDesc = "映画や番組の詳細ページでテーマ曲を静かに再生します。"
        screensaverWakeHint = "いずれかのキーを押して復帰"
        playerSkipCredits = "エンドロールをスキップ"
        playerSkipCommercial = "CMをスキップ"
        playerSkipPreview = "予告をスキップ"
        playerSkippedCommercialUndo = "CMをスキップ • 元に戻す"
        playerSkippedPreviewUndo = "予告をスキップ • 元に戻す"
        playerNightMode = "ナイトモード・セリフ強調"
        playerNightModeHint = "大きな場面と小さなセリフの音量差を抑えます。パススルーでレシーバーに送るドルビー・DTS音声には適用されません。"
        searchRecent = "最近の検索"
        searchClearRecent = "消去"
        playerYoureWatching = "視聴中"
        playerPausedLabel = "一時停止中"
        playerMoreLikeThis = "似ている作品"
        actionRateLike = "好き"
        actionRateDislike = "好みではない"
        actionRateLiked = "好き · 取り消す"
        actionRateDisliked = "好みではない · 取り消す"
        detailsRatingSaved = "ありがとうございます。おすすめに反映します。"
        detailsRatingCleared = "評価を取り消しました。"
        detailsRatingFailed = "評価を保存できませんでした: %s"
        settingsAutoSkipCommercialsTitle = "CMと予告を自動でスキップ"
        settingsAccessibilitySection = "ユーザー補助"
        settingsAudioDescriptionTitle = "音声解説を優先"
        settingsAudioDescriptionDesc = "作品に音声解説トラックがある場合、あなたの言語のものを再生します。"
        settingsTextSizeTitle = "文字サイズ"
        settingsReduceMotionTitle = "視差効果を減らす"
        settingsReduceMotionDesc = "フォーカス時のカードやボタンの拡大と、ホームの予告編自動再生をオフにします。"
        settingsHighContrastTitle = "高コントラストのフォーカス"
        settingsHighContrastDesc = "フォーカス中の項目を太い明るい黄色の枠で囲みます。"
        playerAutoSkipCommercials = "CMと予告をスキップ"
        playerReplayWithSubtitles = "字幕付きで10秒戻る"
        errorHttpAuthRequired = "認証が必要です (HTTP %d)。プロフィールに再ログインするか、サーバー設定でSeerr APIキーを追加してください"
        errorHttpNotFound = "サーバー上にアイテムが見つかりません (HTTP %d)"
        errorHttpAlreadyRequested = "このタイトルはすでにリクエスト済みです (HTTP %d)"
        errorHttpServer = "サーバーエラー (HTTP %d)。JellyfinとSeerrが正常に動作しているか確認してください"
        // 0.9.8
        rowTraktRecommended = "Traktのおすすめ"
        settingsTraktTitle = "Traktと連携"
        settingsTraktDesc = "このプロフィールのホームにTraktのおすすめを追加します。"
        settingsTraktConnected = "連携済み。押すと解除します。"
        settingsTraktCode = "スマートフォンで%1\$sを開き、%2\$sを入力してください。押すとキャンセルします。"
        settingsTraktExpired = "コードの有効期限が切れました。押して再試行してください。"
        settingsTraktDenied = "サインインが拒否されました。"
        settingsTraktFailed = "連携できませんでした: %s"
        rowTopPicksFor = "%sさんへのおすすめ"
        rowBecauseYouLiked = "「%s」が好きなあなたへ"
        rowUnwatchedInLibrary = "ライブラリの未視聴作品"
        rowHiddenGems = "サーバーの隠れた名作"
        rowForgottenInLibrary = "追加したまま未再生"
        rowShortTonight = "時間がない夜に：100分以内の映画"
        rowPopularHousehold = "ご家族に人気"
        rowDirectedBy = "%s監督作品"
        rowStarring = "%s出演作品"
        rateTitle = "評価"
        rateNotForMe = "好みではない"
        rateLike = "好き"
        rateLove = "大好き！"
        rateClear = "評価を削除"
        actionNotInterested = "興味なし"
        rateSavedLike = "ありがとう！「%s」に似た作品を増やします。"
        rateSavedLove = "大好き！「%s」をおすすめに反映します。"
        rateSavedDislike = "了解。「%s」に似た作品を減らします。"
        rateCleared = "評価を削除しました"
        rateFailed = "保存できませんでした: %s"
        notInterestedFeedback = "「%s」はおすすめに表示されなくなります"
        settingsRecommendationsSection = "おすすめ"
        settingsPersonalRowOrderTitle = "視聴傾向でホームの列を並べ替え"
        settingsPersonalRowOrderDesc = "よく使う列が上に移動します。「ホームをカスタマイズ」で並び順を設定した場合は無効です。"
        settingsResetTasteTitle = "おすすめをリセット"
        settingsResetTasteDesc = "このプロフィールの評価、「興味なし」、列の履歴を消去します。"
        settingsResetTasteConfirm = "もう一度押すとリセットします。"
        settingsResetTasteDone = "おすすめをリセットしました。"
        upcomingDateWithYearPattern = "yyyy年M月d日"
        statusNotReleasedYet = "未公開"
        statusNotReleasedWithDate = "未公開 · %s"
        statusReleasesDate = "%s 公開予定"
        statusInTheaters = "劇場公開中 · 配信待ち"
        statusInTheatersWithDate = "劇場公開中 · %s 配信予定"
        statusSearchingForDownload = "ダウンロードを検索中…"
        statusWaitingForApproval = "承認待ち"
        statusWaitingApprovalWithDate = "承認待ち · %s 公開"
        statusReadyToWatch = "視聴可能"
        statusReadyToWatch4k = "視聴可能 (4K)"
        statusSomeEpisodesReady = "一部エピソード視聴可能"
        statusPartiallyReady = "一部視聴可能"
        statusDeclined = "却下済み"
        statusAirsDate = "%s 放送"
        statusComingSoon = "近日公開"
        statusRequestedWaitingRelease = "リクエスト済み · 公開待ち"
        statusRequestedWaitingStreaming = "リクエスト済み · 配信待ち"
        detailsTierSearching = "%s を検索中"
        detailsRequestForRelease = "公開後に自動追加"
        detailsRequestMoreSeasons = "他のシーズンをリクエスト"
        detailsRequestIntroUnreleased = "まだ公開されていません (%s)。今リクエストすると公開後に自動で追加されます。"
        detailsRequestIntroUnreleasedNoDate = "この作品はまだ公開されていません。今リクエストすると公開後に自動で追加されます。"
        detailsRequestIntroTheaters = "現在劇場公開中です。今リクエストすると配信開始後に自動で追加されます。"
        detailsRequestSentUnreleased = "リクエストしました！公開後に自動で追加されます。"
        detailsAdvancedOptions = "詳細オプション"
        detailsHideAdvancedOptions = "詳細オプションを隠す"
        detailsSelectAllMissing = "未取得のみ"
        detailsSelectAllSeasons = "全シーズン"
        detailsEpisodePressToRequest = "決定でリクエスト"
        detailsAlreadyRequestedAirs = "リクエスト済み — %s 放送"
        detailsAlreadyRequestedSoon = "リクエスト済み — 近日公開"
        requestsEmptyDownloading = "現在ダウンロード中の作品はありません。"
        requestsEmptyPending = "待機中のリクエストはありません。"
        requestsEmptyAvailable = "視聴可能になったリクエストはまだありません。"
        requestsShowAll = "すべてのリクエストを表示"
        requestsOpenToWatch = "開いて視聴"
        requestsViewDetails = "詳細を見る"
        searchMoviesAndShows = "映画とTV番組"
        searchNoResultsHint = "別のキーワードを試すか、上のカテゴリーから選んでください。"
        searchClearText = "検索をクリア"
        profileSelectHint = "プロフィールを選んで視聴を始めましょう"
        profileManageHint = "設定・言語・PINを変更するプロフィールを選んでください"
    }
    else -> UiStrings()
}

val LocalStrings = staticCompositionLocalOf { UiStrings() }

object AppStrings {
    val current: UiStrings
        @Composable
        @ReadOnlyComposable
        get() = LocalStrings.current
}
