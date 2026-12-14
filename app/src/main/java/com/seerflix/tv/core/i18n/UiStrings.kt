package com.seerflix.tv.core.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

@Immutable
class UiStrings(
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
    val dvrWatchLive: String = "Watch live",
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
    /** Live TV timeshift: return to the live edge. */
    var playerGoLive: String = "Go live"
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
    var settingsLiveScoresDesc: String = "Show the score of games on Live TV in the guide, the channel banner and Multiview. Scores come from ESPN's public scoreboard."
        internal set

    override fun equals(other: Any?): Boolean =
        this === other || (other is UiStrings && languageCode == other.languageCode)

    override fun hashCode(): Int = languageCode.hashCode()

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
    var iptvLoadingFullListSearch: String = "Getting the full list from your provider to search it. This is only slow the first time."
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
    var iptvConnectDesc: String = "Enter the Xtream Codes details from your provider (server, username, password). You can also paste the whole M3U link that has username= and password= in it."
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
    var iptvPreviewSettingDesc: String = "Plays the channel you're on in the side panel of the channel list. Uses one of your line's connections."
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
    var settingsNightModeAutoDesc: String = "Turns Night Mode (even volume, clearer dialogue) on by itself from %1\$s to %2\$s."
        internal set
    var sleepTimerEndOfProgramme: String = "End of programme"
        internal set
}


val SupportedLanguages = listOf(
    "en" to "English",
    "es" to "Español",
    "fr" to "Français",
    "de" to "Deutsch",
    "ja" to "日本語"
)

private val UI_STRINGS_EN: UiStrings by lazy { UiStrings() }

fun stringsForLanguage(code: String): UiStrings = when (code.lowercase()) {
    "es" -> UI_STRINGS_ES
    "fr" -> UI_STRINGS_FR
    "de" -> UI_STRINGS_DE
    "ja" -> UI_STRINGS_JA
    else -> UI_STRINGS_EN
}

val LocalStrings = staticCompositionLocalOf { UiStrings() }

object AppStrings {
    val current: UiStrings
        @Composable
        @ReadOnlyComposable
        get() = LocalStrings.current
}
