package com.example

import com.example.data.model.AvailabilityStatus
import com.example.data.model.ConversationItem
import com.example.data.model.FriendRequestItem
import com.example.data.model.LyricAnalyzer
import com.example.data.model.ProfileValidation
import com.example.data.model.ProjectType
import com.example.data.model.PublicProfile
import com.example.data.model.RequestStatus
import com.example.data.model.UserSettings
import com.example.data.model.pairDocumentId
import com.example.ui.viewmodel.SocialSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun lyricAnalyzer_countsSyllablesWordsLinesAndSections() {
        val lyrics = """
            [Intro]
            Cold light on the glass
            [Chorus]
            Absolute zero
        """.trimIndent()

        val line1Stats = LyricAnalyzer.analyze(lyrics, lyrics.indexOf("Cold"))
        assertEquals(2, line1Stats.currentLineNumber)
        assertEquals(5, line1Stats.currentLineSyllables)
        assertEquals(7, line1Stats.wordCount)
        assertEquals(2, line1Stats.lyricLineCount)
        assertEquals(listOf("Intro", "Chorus"), line1Stats.sections.map { it.label })

        val headerStats = LyricAnalyzer.analyze(lyrics, 0)
        assertEquals(1, headerStats.currentLineNumber)
        assertEquals(0, headerStats.currentLineSyllables)
        assertEquals(listOf(0, 5, 0, 5), headerStats.lines.map { it.syllables })
        assertEquals(10, headerStats.totalSyllables)
    }

    @Test
    fun lyricAnalyzer_detectsRhymesAndRhymeSchemes() {
        val ababLyrics = """
            [Verse]
            Midnight rain falls on the street
            Shadow dancing in the glow
            Every step becomes a beat
            Watching silver rivers flow
        """.trimIndent()

        val stats = LyricAnalyzer.analyze(ababLyrics, 0)
        assertEquals("ABAB", stats.overallSchemePattern)
        assertEquals("Alternate Rhyme", stats.overallSchemeLabel)
        assertEquals(2, stats.rhymeGroups.size)
        assertEquals(listOf("street", "beat"), stats.rhymeGroups[0].words)
        assertEquals(listOf("glow", "flow"), stats.rhymeGroups[1].words)
        assertEquals(1, stats.sectionSchemes.size)
        assertEquals("Verse", stats.sectionSchemes[0].sectionLabel)
        assertEquals("ABAB", stats.sectionSchemes[0].pattern)

        assertEquals("Couplets", LyricAnalyzer.classifyScheme("AABB"))
        assertEquals("Ballad Quatrain", LyricAnalyzer.classifyScheme("ABCB"))
        assertEquals("Enclosed Rhyme", LyricAnalyzer.classifyScheme("ABBA"))
        assertEquals("Free Verse", LyricAnalyzer.classifyScheme("ABCD"))
    }

    @Test
    fun lyricAnalyzer_detectsInternalAndSlantRhymesAndParsesStructures() {
        val lyrics = """
            [Verse]
            Light in the night feels cold
            Holding on to gold

            [Chorus]
            No rain in the lane
            We move and prove it
        """.trimIndent()

        val stats = LyricAnalyzer.analyze(lyrics, 0)
        assertTrue(stats.internalRhymes.any { it.lineNumber == 2 && it.words.containsAll(listOf("Light", "night")) })
        assertTrue(stats.internalRhymes.any { it.lineNumber == 6 && it.words.containsAll(listOf("rain", "lane")) })
        assertTrue(stats.internalRhymes.any { it.lineNumber == 7 && it.words.containsAll(listOf("move", "prove")) })

        val blocks = LyricAnalyzer.parseStructures(lyrics)
        assertEquals(2, blocks.size)
        assertEquals("Verse", blocks[0].label)
        assertEquals("Chorus", blocks[1].label)

        val serialized = LyricAnalyzer.serializeStructures(blocks)
        val reparsed = LyricAnalyzer.parseStructures(serialized)
        assertEquals(blocks.map { it.label to it.body }, reparsed.map { it.label to it.body })

        val slantLyrics = """
            Time slips away tonight
            Lost in the neon mind
        """.trimIndent()
        val slantStats = LyricAnalyzer.analyze(slantLyrics, 0)
        assertTrue(slantStats.slantPairs.any {
            setOf(it.wordA.lowercase(), it.wordB.lowercase()) == setOf("tonight", "mind")
        })
    }

    @Test
    fun projectType_validatesTrackCountRanges() {
        assertFalse(ProjectType.ALBUM.isTrackCountValid(8))
        assertTrue(ProjectType.ALBUM.isTrackCountValid(9))
        assertTrue(ProjectType.EP.isTrackCountValid(5))
        assertFalse(ProjectType.EP.isTrackCountValid(8))
        assertTrue(ProjectType.SINGLE.isTrackCountValid(1))
        assertFalse(ProjectType.SINGLE.isTrackCountValid(3))
    }

    @Test
    fun profileValidation_validatesOptionalEmailUsernameAndDisplayName() {
        assertNull(ProfileValidation.validateEmail("  Nova@Studio.FM "))
        assertEquals("nova@studio.fm", ProfileValidation.normalizeEmail("  Nova@Studio.FM "))
        assertNotNull(ProfileValidation.validateEmail("not-an-email"))
        assertNull(ProfileValidation.validateEmail(""))
        assertNotNull(ProfileValidation.validateRequiredEmail(""))
        assertNotNull(ProfileValidation.validateRequiredEmail("not-an-email"))
        assertNull(ProfileValidation.validateRequiredEmail("Nova@Studio.FM"))

        assertNull(ProfileValidation.validateUsername("zero_01"))
        assertNotNull(ProfileValidation.validateUsername("ab"))
        assertNotNull(ProfileValidation.validateUsername("bad user!"))

        assertNull(ProfileValidation.validateDisplayName("Nova Zero"))
        assertNotNull(ProfileValidation.validateDisplayName("   "))
    }

    @Test
    fun userSettings_parsesRolesAvailabilityAndBannerColors() {
        val profile = UserSettings(
            email = "nova@studio.fm",
            username = "nova_zero",
            displayName = "Nova Zero",
            roles = "Songwriter, Producer, Vocalist",
            availabilityStatus = "studio",
            bannerAH = 195L,
            bannerAS = 85L,
            bannerAL = 42L
        )
        assertEquals(listOf("Songwriter", "Producer", "Vocalist"), profile.roleList())
        assertEquals(AvailabilityStatus.STUDIO, profile.availability())
        assertEquals("Nova Zero", profile.effectiveTitle())
        assertEquals(195, profile.bannerAColor().h)
    }

    @Test
    fun socialModels_buildDeterministicPairIdsAndInboxBadgeCounts() {
        assertEquals("alice_bob", pairDocumentId("bob", "alice"))
        assertEquals("alice_bob", pairDocumentId("alice", "bob"))

        val pub = PublicProfile(
            userId = "u2",
            username = "echo_beat",
            displayName = "Echo Beat",
            roles = "Producer, Mixing Engineer",
            bannerMode = "media"
        )
        assertEquals(listOf("Producer", "Mixing Engineer"), pub.roleList())
        assertEquals("grad", pub.toBannerSettings().bannerMode)

        val friendIn = FriendRequestItem(
            id = "u1_u2",
            fromUserId = "u2",
            toUserId = "u1",
            participantUids = listOf("u1", "u2"),
            fromUsername = "echo_beat",
            fromDisplayName = "Echo Beat",
            status = RequestStatus.PENDING.key
        )
        val msgReqIn = ConversationItem(
            id = "u1_u3",
            participantUids = listOf("u1", "u3"),
            requesterId = "u3",
            recipientId = "u1",
            requesterUsername = "luna",
            requestStatus = RequestStatus.PENDING.key,
            unreadByUid = "u1"
        )
        val activeUnread = ConversationItem(
            id = "u1_u4",
            participantUids = listOf("u1", "u4"),
            requesterId = "u4",
            recipientId = "u1",
            requestStatus = RequestStatus.ACCEPTED.key,
            unreadByUid = "u1"
        )

        val snapshot = SocialSnapshot(
            friendRequests = listOf(friendIn),
            conversations = listOf(msgReqIn, activeUnread)
        )
        assertEquals(3, snapshot.unreadBadgeCount("u1"))
        assertEquals(1, snapshot.incomingFriendRequests("u1").size)
        assertEquals(1, snapshot.incomingMessageRequests("u1").size)
        assertEquals(1, snapshot.activeAndOutgoingConversations("u1").size)
    }

    @Test
    fun savedAccountSession_upsertsDeduplicatesAndRemoves() {
        val acc1 = com.example.data.local.SavedAccountSession(
            slotName = "[DEFAULT]",
            uid = "u1",
            email = "alice@gmail.com",
            displayName = "Alice",
            username = "alice_beats",
            lastUsedEpochMs = 100L
        )
        val acc2 = com.example.data.local.SavedAccountSession(
            slotName = "studio_slot_1",
            uid = "u2",
            email = "bob@gmail.com",
            displayName = "",
            username = "",
            lastUsedEpochMs = 200L
        )
        assertEquals("bob", acc2.effectiveTitle())

        var list = com.example.data.local.SavedAccountSession.upsert(emptyList(), acc1)
        list = com.example.data.local.SavedAccountSession.upsert(list, acc2)
        assertEquals(listOf("u2", "u1"), list.map { it.uid })

        val updatedAcc1 = acc1.copy(lastUsedEpochMs = 300L, username = "alice_v2")
        list = com.example.data.local.SavedAccountSession.upsert(list, updatedAcc1)
        assertEquals(listOf("u1", "u2"), list.map { it.uid })
        assertEquals("alice_v2", list.first().username)

        val remaining = com.example.data.local.SavedAccountSession.removeByUid(list, "u1")
        assertEquals(listOf("u2"), remaining.map { it.uid })
    }

    @Test
    fun collabRole_flagsAndHigherOfPrecedenceWorkCorrectly() {
        assertTrue(com.example.data.model.CollabRole.COMMENTER.canComment)
        assertFalse(com.example.data.model.CollabRole.COMMENTER.canWriteLyricsAndNotes)
        assertFalse(com.example.data.model.CollabRole.COMMENTER.canEditMetadataAndCover)
        assertFalse(com.example.data.model.CollabRole.COMMENTER.canManageTeam)

        assertTrue(com.example.data.model.CollabRole.WRITER.canComment)
        assertTrue(com.example.data.model.CollabRole.WRITER.canWriteLyricsAndNotes)
        assertFalse(com.example.data.model.CollabRole.WRITER.canEditMetadataAndCover)
        assertFalse(com.example.data.model.CollabRole.WRITER.canManageTeam)

        assertTrue(com.example.data.model.CollabRole.ADMIN.canComment)
        assertTrue(com.example.data.model.CollabRole.ADMIN.canWriteLyricsAndNotes)
        assertTrue(com.example.data.model.CollabRole.ADMIN.canEditMetadataAndCover)
        assertTrue(com.example.data.model.CollabRole.ADMIN.canManageTeam)

        assertTrue(com.example.data.model.CollabRole.HOST.canManageTeam)

        assertEquals(
            com.example.data.model.CollabRole.WRITER,
            com.example.data.model.CollabRole.higherOf(
                com.example.data.model.CollabRole.COMMENTER,
                com.example.data.model.CollabRole.WRITER
            )
        )
        assertEquals(
            com.example.data.model.CollabRole.ADMIN,
            com.example.data.model.CollabRole.higherOf(
                com.example.data.model.CollabRole.ADMIN,
                com.example.data.model.CollabRole.WRITER
            )
        )
        assertEquals(
            com.example.data.model.CollabRole.COMMENTER,
            com.example.data.model.CollabRole.higherOf(null, com.example.data.model.CollabRole.COMMENTER)
        )
    }

    @Test
    fun collabHelpers_normalizeBlacklistUsernameAndExtractLineSelection() {
        assertEquals(
            "alice_zero",
            com.example.data.model.normalizeBlacklistUsername("  @Alice_Zero  ")
        )
        assertEquals(
            "echo",
            com.example.data.model.normalizeBlacklistUsername("ECHO")
        )

        val lyrics = """
            [Verse 1]
            Silver frost on the window pane
            Shadows echo in the dark
            [Chorus]
            Absolute zero tonight
        """.trimIndent()

        // Collapsed selection returns null
        assertNull(com.example.data.model.CollabSelectionHelper.extractLineSelection(lyrics, 12, 12))

        val start = lyrics.indexOf("Silver")
        val end = lyrics.indexOf("dark") + "dark".length
        val selected = com.example.data.model.CollabSelectionHelper.extractLineSelection(lyrics, start, end)
        assertNotNull(selected)
        assertEquals(2, selected!!.lineStart)
        assertEquals(3, selected.lineEnd)
        assertEquals("Verse 1", selected.structureLabel)
        assertTrue(selected.quotedText.contains("Silver frost"))
        assertTrue(selected.quotedText.contains("Shadows echo"))
    }

    @Test
    fun collabSnapshot_resolvesEffectiveRolesSharedListsAndPendingInvites() {
        val myUid = "u_me"
        val ownerId = "u_host"
        val folder = com.example.data.model.ProjectFolder(
            id = "f1",
            userId = ownerId,
            name = "Winter EP",
            collaboratorUids = listOf(myUid),
            collabRoles = mapOf(myUid to "commenter")
        )
        val folderTrack = com.example.data.model.TrackItem(
            id = "t1",
            userId = ownerId,
            folderId = "f1",
            name = "Ice Signal",
            collaboratorUids = listOf(myUid),
            collabRoles = mapOf(myUid to "writer")
        )
        val standaloneTrack = com.example.data.model.TrackItem(
            id = "t2",
            userId = ownerId,
            folderId = "other_folder",
            name = "Solo Drift",
            collaboratorUids = listOf(myUid),
            collabRoles = mapOf(myUid to "admin")
        )
        val pendingIn = com.example.data.model.CollabInviteItem(
            id = "inv1",
            collabId = "folder_u_host_f2",
            toUserId = myUid,
            fromUserId = ownerId,
            projectTitle = "Neon Tape",
            role = "writer",
            status = RequestStatus.PENDING.key
        )
        val declinedIn = pendingIn.copy(id = "inv2", status = RequestStatus.DECLINED.key)

        val snap = com.example.ui.viewmodel.CollabSnapshot(
            collabProjects = emptyList(),
            collabInvites = listOf(pendingIn, declinedIn),
            sharedFolders = listOf(folder),
            sharedTracks = listOf(folderTrack, standaloneTrack)
        )

        assertEquals(
            com.example.data.model.CollabRole.COMMENTER,
            snap.effectiveRoleForFolder(folder, myUid)
        )
        assertEquals(
            com.example.data.model.CollabRole.WRITER,
            snap.effectiveRoleForTrack(folderTrack, folder, myUid)
        )
        assertEquals(
            com.example.data.model.CollabRole.ADMIN,
            snap.effectiveRoleForTrack(standaloneTrack, null, myUid)
        )
        assertEquals(listOf("f1"), snap.sharedFoldersForUser(myUid).map { it.id })
        assertEquals(listOf("t2"), snap.sharedStandaloneTracks(myUid).map { it.id })
        assertEquals(listOf("inv1"), snap.pendingIncomingInvites(myUid).map { it.id })

        assertEquals(
            com.example.data.model.CollabRole.COMMENTER,
            snap.effectiveRoleForFolderId(ownerId, "f1", myUid)
        )
        assertEquals(
            com.example.data.model.CollabRole.WRITER,
            snap.effectiveRoleForTrackId(ownerId, "t1", "f1", myUid)
        )
        assertEquals(
            com.example.data.model.CollabRole.ADMIN,
            snap.effectiveRoleForTrackId(ownerId, "t2", "", myUid)
        )
        assertNull(snap.effectiveRoleForTrackId(ownerId, "nonexistent", "", myUid))
    }

    @Test
    fun exactUsernameRegex_requiresCompleteValidHandle() {
        val regex = com.example.data.repository.SocialRepository.EXACT_USERNAME_REGEX
        assertFalse(regex.matches(""))
        assertFalse(regex.matches("ab"))
        assertFalse(regex.matches("BadCap"))
        assertFalse(regex.matches("bad space"))
        assertTrue(regex.matches("abc"))
        assertTrue(regex.matches("glowy_1223"))
    }

    @Test
    fun showcaseFilterAndSort_filtersAlbumsEpsSinglesSongsSharedSavedAndSortsCorrectly() {
        val me = "u_me"
        val rAlbum = com.example.data.model.PublicReleaseItem(
            id = "rel_1",
            ownerId = "u_other",
            sourceFolderId = "f_shared",
            ownerDisplayName = "Luna",
            ownerUsername = "luna_vibe",
            releaseType = "folder",
            projectType = "album",
            title = "Midnight Drift",
            genre = "Synthpop",
            mood = "Nocturnal",
            releaseTag = "Final",
            likeCount = 5L,
            savedByUids = listOf(me),
            tracks = listOf(com.example.data.model.ReleaseTrackEntry(trackId = "t1", name = "Ice Echo"))
        )
        val rEp = com.example.data.model.PublicReleaseItem(
            id = "rel_ep",
            ownerId = "u_other2",
            sourceFolderId = "f_ep",
            ownerDisplayName = "Kai",
            ownerUsername = "kai_waves",
            releaseType = "folder",
            projectType = "ep",
            title = "Frost Bite",
            genre = "Ambient",
            releaseTag = "Demo",
            likeCount = 2L
        )
        val rSingle = com.example.data.model.PublicReleaseItem(
            id = "rel_single",
            ownerId = "u_other3",
            sourceFolderId = "f_single",
            ownerDisplayName = "Sora",
            ownerUsername = "sora_keys",
            releaseType = "folder",
            projectType = "single",
            title = "Glass Skyline",
            genre = "Indie",
            releaseTag = "WIP",
            likeCount = 3L
        )
        val rSong = com.example.data.model.PublicReleaseItem(
            id = "rel_2",
            ownerId = me,
            sourceTrackId = "t_mine",
            ownerDisplayName = "Nova",
            ownerUsername = "nova_zero",
            releaseType = "track",
            projectType = "song",
            title = "Aurora",
            genre = "Indie",
            mood = "Bright",
            releaseTag = "Demo",
            likeCount = 12L,
            savedByUids = emptyList(),
            tracks = listOf(com.example.data.model.ReleaseTrackEntry(trackId = "t2", name = "Aurora"))
        )

        val all = listOf(rAlbum, rEp, rSingle, rSong)
        assertEquals(
            listOf("rel_1"),
            com.example.ui.viewmodel.ShowcaseViewModel.filterAndSortReleases(
                all, com.example.data.model.ShowcaseFilter.ALBUMS, com.example.data.model.ShowcaseSortMode.RECENT, "", me
            ).map { it.id }
        )
        assertEquals(
            listOf("rel_ep"),
            com.example.ui.viewmodel.ShowcaseViewModel.filterAndSortReleases(
                all, com.example.data.model.ShowcaseFilter.EPS, com.example.data.model.ShowcaseSortMode.RECENT, "", me
            ).map { it.id }
        )
        assertEquals(
            listOf("rel_single"),
            com.example.ui.viewmodel.ShowcaseViewModel.filterAndSortReleases(
                all, com.example.data.model.ShowcaseFilter.SINGLES, com.example.data.model.ShowcaseSortMode.RECENT, "", me
            ).map { it.id }
        )
        assertEquals(
            listOf("rel_2"),
            com.example.ui.viewmodel.ShowcaseViewModel.filterAndSortReleases(
                all, com.example.data.model.ShowcaseFilter.SONGS, com.example.data.model.ShowcaseSortMode.RECENT, "", me
            ).map { it.id }
        )
        assertEquals(
            listOf("rel_1"),
            com.example.ui.viewmodel.ShowcaseViewModel.filterAndSortReleases(
                list = all,
                filter = com.example.data.model.ShowcaseFilter.SHARED_WITH_ME,
                sort = com.example.data.model.ShowcaseSortMode.RECENT,
                query = "",
                currentUserId = me,
                sharedFolderIds = setOf("f_shared")
            ).map { it.id }
        )
        assertEquals(
            listOf("rel_1"),
            com.example.ui.viewmodel.ShowcaseViewModel.filterAndSortReleases(
                all, com.example.data.model.ShowcaseFilter.SAVED, com.example.data.model.ShowcaseSortMode.RECENT, "", me
            ).map { it.id }
        )
        assertEquals(
            listOf("rel_2", "rel_1", "rel_single", "rel_ep"),
            com.example.ui.viewmodel.ShowcaseViewModel.filterAndSortReleases(
                all, com.example.data.model.ShowcaseFilter.ALL, com.example.data.model.ShowcaseSortMode.MOST_LIKED, "", me
            ).map { it.id }
        )
        assertEquals(
            listOf("rel_2", "rel_ep", "rel_single", "rel_1"),
            com.example.ui.viewmodel.ShowcaseViewModel.filterAndSortReleases(
                all, com.example.data.model.ShowcaseFilter.ALL, com.example.data.model.ShowcaseSortMode.ALPHA, "", me
            ).map { it.id }
        )
        assertEquals(
            listOf("rel_1"),
            com.example.ui.viewmodel.ShowcaseViewModel.filterAndSortReleases(
                all, com.example.data.model.ShowcaseFilter.ALL, com.example.data.model.ShowcaseSortMode.RECENT, "Ice Echo", me
            ).map { it.id }
        )
        // Search is scoped to release title / track names, not artist username
        assertTrue(
            com.example.ui.viewmodel.ShowcaseViewModel.filterAndSortReleases(
                all, com.example.data.model.ShowcaseFilter.ALL, com.example.data.model.ShowcaseSortMode.RECENT, "luna_vibe", me
            ).isEmpty()
        )
        assertEquals(
            listOf("rel_2"),
            com.example.ui.viewmodel.ShowcaseViewModel.filterAndSortReleases(
                all, com.example.data.model.ShowcaseFilter.MINE, com.example.data.model.ShowcaseSortMode.RECENT, "", me
            ).map { it.id }
        )
        assertEquals(
            listOf("rel_1"),
            com.example.ui.viewmodel.ShowcaseViewModel.filterAndSortReleases(
                all, com.example.data.model.ShowcaseFilter.ALL, com.example.data.model.ShowcaseSortMode.RECENT, "", me, stageTag = "Final"
            ).map { it.id }
        )
    }

    @Test
    fun publicReleaseMetrics_computeWordCountAverageBpmAndShareSummary() {
        val release = com.example.data.model.PublicReleaseItem(
            id = "rel_metrics",
            ownerId = "u1",
            ownerDisplayName = "Nova",
            ownerUsername = "nova_zero",
            releaseType = "folder",
            projectType = "ep",
            title = "Cobalt Sky",
            genre = "Synthpop",
            mood = "Dreamy",
            releaseTag = "Demo",
            credits = "Produced by Nova",
            tracks = listOf(
                com.example.data.model.ReleaseTrackEntry(
                    trackId = "t1",
                    name = "Signal",
                    bpm = 120L,
                    lyrics = "Cold silver light on the bay"
                ),
                com.example.data.model.ReleaseTrackEntry(
                    trackId = "t2",
                    name = "Horizon",
                    bpm = 140L,
                    lyrics = "Drift into midnight"
                )
            )
        )
        assertEquals(9, release.totalWordCount())
        assertEquals(130L, release.averageBpm())
        val summary = release.formatShareSummary()
        assertTrue(summary.contains("Cobalt Sky (EP · Demo)"))
        assertTrue(summary.contains("Credits: Produced by Nova"))
        assertTrue(summary.contains("1. Signal · 120 BPM"))
        assertTrue(summary.contains("2. Horizon · 140 BPM"))
    }

    @Test
    fun voiceMemoItem_categoryAndAuthorFallbacksWork() {
        val entireSongMemo = com.example.data.model.VoiceMemoItem(
            id = "m1",
            name = "Main Hook Idea",
            structureLabel = "",
            authorUsername = "nova_zero",
            authorDisplayName = ""
        )
        assertEquals("Entire Song", entireSongMemo.categoryLabel())
        assertEquals("nova_zero", entireSongMemo.authorTitle())

        val sectionMemo = entireSongMemo.copy(
            id = "m2",
            structureLabel = "Chorus",
            authorDisplayName = "Nova Zero"
        )
        assertEquals("Chorus", sectionMemo.categoryLabel())
        assertEquals("Nova Zero", sectionMemo.authorTitle())
    }

    @Test
    fun publicReleaseVibeReactionsGenreFilterAndSortModesWork() {
        val me = "u_me"
        val relA = com.example.data.model.PublicReleaseItem(
            id = "rel_a",
            ownerId = "u1",
            title = "Neon Rain",
            genre = "Synthpop, Indie",
            likeCount = 4L,
            commentCount = 15L,
            savedByUids = listOf(me),
            fireUids = listOf(me, "u2"),
            lyricLoveUids = listOf("u3"),
            collabVoteUids = listOf(me),
            tracks = listOf(
                com.example.data.model.ReleaseTrackEntry(
                    trackId = "t1",
                    name = "Neon Rain",
                    lyrics = "[Chorus]\nCold silver sparks in the dark\nWaiting for dawn to arrive\nThird line hidden"
                )
            )
        )
        val relB = com.example.data.model.PublicReleaseItem(
            id = "rel_b",
            ownerId = "u2",
            title = "Midnight Jazz",
            genre = "Lo-Fi",
            likeCount = 10L,
            commentCount = 2L,
            savedByUids = listOf(me, "u3", "u4"),
            tracks = emptyList()
        )

        assertTrue(relA.hasFireReaction(me))
        assertFalse(relA.hasLyricReaction(me))
        assertTrue(relA.hasCollabReaction(me))
        assertEquals(4, relA.totalReactionsCount())
        assertEquals(
            "Cold silver sparks in the dark\nWaiting for dawn to arrive",
            relA.leadLyricExcerpt(2)
        )
        assertEquals("", relB.leadLyricExcerpt(2))

        val list = listOf(relA, relB)
        assertEquals(
            listOf("rel_a"),
            com.example.ui.viewmodel.ShowcaseViewModel.filterAndSortReleases(
                list = list,
                filter = com.example.data.model.ShowcaseFilter.ALL,
                sort = com.example.data.model.ShowcaseSortMode.RECENT,
                query = "",
                currentUserId = me,
                genreTag = "indie"
            ).map { it.id }
        )
        assertEquals(
            listOf("rel_a", "rel_b"),
            com.example.ui.viewmodel.ShowcaseViewModel.filterAndSortReleases(
                list = list,
                filter = com.example.data.model.ShowcaseFilter.ALL,
                sort = com.example.data.model.ShowcaseSortMode.MOST_DISCUSSED,
                query = "",
                currentUserId = me
            ).map { it.id }
        )
        assertEquals(
            listOf("rel_b", "rel_a"),
            com.example.ui.viewmodel.ShowcaseViewModel.filterAndSortReleases(
                list = list,
                filter = com.example.data.model.ShowcaseFilter.ALL,
                sort = com.example.data.model.ShowcaseSortMode.MOST_SAVED,
                query = "",
                currentUserId = me
            ).map { it.id }
        )
    }

    @Test
    fun offlineRhymeFinder_findsPerfectAndSlantRhymes() {
        val rhymes = com.example.ui.components.OfflineRhymeFinder.findRhymes("night")
        assertTrue(rhymes.perfect.contains("light"))
        assertTrue(rhymes.perfect.contains("bright"))
        assertFalse(rhymes.perfect.contains("night"))
        assertTrue(rhymes.slant.isNotEmpty() || rhymes.perfect.isNotEmpty())
    }

    @Test
    fun userSettings_defaultsToDarkModeAndBlueGradient() {
        val defaults = UserSettings()
        assertEquals("dark", defaults.theme)
        assertEquals("grad", defaults.accentMode)
        assertEquals(222L, defaults.accentAH)
        assertEquals(88L, defaults.accentAS)
        assertEquals(38L, defaults.accentAL)
        assertEquals(198L, defaults.accentBH)
        assertEquals(94L, defaults.accentBS)
        assertEquals(64L, defaults.accentBL)
    }

    @Test
    fun showcasePickReleaseOfTheDay_requiresLikesAndHonorsOverride() {
        val unliked = com.example.data.model.PublicReleaseItem(id = "r_zero", title = "Zero", likeCount = 0L)
        val likedA = com.example.data.model.PublicReleaseItem(id = "r_a", title = "Frost", likeCount = 1L)
        val likedB = com.example.data.model.PublicReleaseItem(id = "r_b", title = "Snow", likeCount = 7L)

        assertNull(
            com.example.ui.viewmodel.ShowcaseViewModel.pickReleaseOfTheDay(
                releases = listOf(unliked),
                utcEpochDay = 20000L
            )
        )

        val picked = com.example.ui.viewmodel.ShowcaseViewModel.pickReleaseOfTheDay(
            releases = listOf(unliked, likedA, likedB),
            utcEpochDay = 20000L
        )
        assertNotNull(picked)
        assertTrue(picked!!.likeCount >= 1L)
        assertEquals(
            picked.id,
            com.example.ui.viewmodel.ShowcaseViewModel.pickReleaseOfTheDay(
                releases = listOf(unliked, likedA, likedB),
                utcEpochDay = 20000L
            )?.id
        )

        val overridden = com.example.ui.viewmodel.ShowcaseViewModel.pickReleaseOfTheDay(
            releases = listOf(unliked, likedA, likedB),
            overrideReleaseId = "r_zero",
            utcEpochDay = 20000L
        )
        assertEquals("r_zero", overridden?.id)
    }

    @Test
    fun passwordValidationAndSyntheticEmail_workCorrectly() {
        assertNotNull(ProfileValidation.validatePassword("12345"))
        assertNull(ProfileValidation.validatePassword("123456"))
        assertNotNull(ProfileValidation.validateConfirmPassword("secret123", "secret124"))
        assertNull(ProfileValidation.validateConfirmPassword("secret123", "secret123"))
        assertEquals(
            "nova_zero@users.absolutezero.app",
            ProfileValidation.syntheticAuthEmail("Nova_Zero")
        )
    }

    @Test
    fun moderationTerminationWarningLogAndLockModels_workCorrectly() {
        val terminatedBan = com.example.data.model.AccountBan(
            id = "u_bad",
            userId = "u_bad",
            username = "bad_actor",
            reason = "Severe abuse",
            permanent = true,
            terminated = true
        )
        assertTrue(terminatedBan.isTerminatedAccount())
        assertTrue(terminatedBan.isActiveAt())

        val permBanOnly = terminatedBan.copy(terminated = false)
        assertFalse(permBanOnly.isTerminatedAccount())
        assertTrue(permBanOnly.isActiveAt())

        val warningFinal = com.example.data.model.AccountWarning(
            id = "w1",
            userId = "u_warn",
            title = "Conduct Notice",
            message = "Please keep comments constructive.",
            severity = "final"
        )
        assertEquals("Final Warning", warningFinal.severityLabel())

        val logEntry = com.example.data.model.ModerationLogEntry(
            id = "l1",
            actorUid = "owner_1",
            actorUsername = "owner",
            actorRole = "owner",
            action = "TERMINATE_ACCOUNT",
            targetUid = "u_bad",
            targetLabel = "@bad_actor",
            details = "Severe abuse"
        )
        assertEquals("TERMINATE_ACCOUNT", logEntry.action)

        val lockConfig = com.example.data.model.ShowcaseConfig(
            id = "showcase",
            featuredReleaseId = "rel_1",
            submissionsLocked = true,
            lockReason = "Scheduled review"
        )
        assertTrue(lockConfig.submissionsLocked)
        assertEquals("Scheduled review", lockConfig.lockReason)
    }

    @Test
    fun viewerRole_projectTypeUpgrade_banTimeUnits_andShowcaseTracksLabel() {
        val viewer = com.example.data.model.CollabRole.VIEWER
        assertFalse(viewer.canComment)
        assertFalse(viewer.canWriteLyricsAndNotes)
        assertFalse(viewer.canEditMetadataAndCover)
        assertFalse(viewer.canManageTeam)
        assertFalse(viewer.canManageVersionHistory)
        assertEquals("Viewer", viewer.label)
        assertEquals(
            com.example.data.model.CollabRole.COMMENTER,
            com.example.data.model.CollabRole.higherOf(viewer, com.example.data.model.CollabRole.COMMENTER)
        )
        assertTrue(com.example.data.model.CollabRole.ADMIN.canManageVersionHistory)
        assertFalse(com.example.data.model.CollabRole.WRITER.canManageVersionHistory)

        assertNull(ProjectType.SINGLE.suggestedNextType(2))
        assertEquals(ProjectType.EP, ProjectType.SINGLE.suggestedNextType(3))
        assertEquals(ProjectType.ALBUM, ProjectType.SINGLE.suggestedNextType(8))
        assertNull(ProjectType.EP.suggestedNextType(7))
        assertEquals(ProjectType.ALBUM, ProjectType.EP.suggestedNextType(8))
        assertNull(ProjectType.ALBUM.suggestedNextType(12))

        assertEquals(15L * 60_000L, com.example.data.model.BanTimeUnit.MINUTES.toDurationMs(15L))
        assertEquals("1 Minute", com.example.data.model.BanTimeUnit.MINUTES.format(1L))
        assertEquals("45 Minutes", com.example.data.model.BanTimeUnit.MINUTES.format(45L))
        assertEquals("14 Days", com.example.data.model.BanTimeUnit.DAYS.format(14L))
        assertEquals("2 Months", com.example.data.model.BanTimeUnit.MONTHS.format(2L))

        assertEquals("Tracks", com.example.data.model.ShowcaseFilter.SONGS.label)
        assertEquals(135L, UserSettings().accentAngleDeg)
        assertTrue(UserSettings().fxEnabled)
    }

    @Test
    fun altTakesStructureSwapper_swapsSpecificSectionsAndPreservesRestOfSong() {
        val song = """
            [Verse]
            Midnight rain on the glass
            Shadow steps in the dark

            [Chorus]
            Cold neon skyline
            Hold on till dawn

            [Verse]
            Static hum on the wire
        """.trimIndent()

        val targets = com.example.data.model.AltTakesStructureSwapper.buildTargets(song)
        assertEquals(
            listOf("Entire Song", "Verse", "Chorus", "Verse 2"),
            targets.map { it.label }
        )

        val chorusTarget = targets.first { it.label == "Chorus" }
        assertEquals(
            "Cold neon skyline\nHold on till dawn",
            com.example.data.model.AltTakesStructureSwapper.extractTargetBody(song, chorusTarget)
        )

        val (updatedMain, displacedAlt) = com.example.data.model.AltTakesStructureSwapper.swapAltWithTarget(
            mainLyrics = song,
            altText = "[Chorus]\nBright velvet horizon\nDancing till sunrise",
            target = chorusTarget
        )
        assertEquals("Cold neon skyline\nHold on till dawn", displacedAlt)
        assertTrue(updatedMain.contains("[Verse]\nMidnight rain on the glass"))
        assertTrue(updatedMain.contains("[Chorus]\nBright velvet horizon\nDancing till sunrise"))
        assertTrue(updatedMain.contains("[Verse]\nStatic hum on the wire"))
        assertFalse(updatedMain.contains("[Chorus]\n[Chorus]"))

        // Swapping back restores original Chorus cleanly
        val (restoredMain, restoredAlt) = com.example.data.model.AltTakesStructureSwapper.swapAltWithTarget(
            mainLyrics = updatedMain,
            altText = displacedAlt,
            target = chorusTarget
        )
        assertEquals("Bright velvet horizon\nDancing till sunrise", restoredAlt)
        assertEquals(
            "Cold neon skyline\nHold on till dawn",
            com.example.data.model.AltTakesStructureSwapper.extractTargetBody(restoredMain, chorusTarget)
        )

        val plainSong = "Just plain lines\nWith no headers"
        assertEquals(
            listOf("Entire Song"),
            com.example.data.model.AltTakesStructureSwapper.buildTargets(plainSong).map { it.label }
        )
    }

    @Test
    fun mentionParser_extractsDetectsInsertsAndResolvesSafely() {
        val text = "Hey @Nova_Zero and @echo_beat plus @nova_zero check [chorus]"
        assertEquals(
            listOf("nova_zero", "echo_beat"),
            com.example.data.model.MentionParser.extractMentionedUsernames(text)
        )

        val draft = "Loop in @no"
        assertEquals("no", com.example.data.model.MentionParser.detectActiveMentionQuery(draft, draft.length))
        assertNull(com.example.data.model.MentionParser.detectActiveMentionQuery("email@domain.com", 16))

        val (insertedText, insertedCursor) = com.example.data.model.MentionParser.insertMention(
            text = draft,
            cursorPosition = draft.length,
            username = "nova_zero"
        )
        assertEquals("Loop in @nova_zero ", insertedText)
        assertEquals(insertedText.length, insertedCursor)

        val nova = PublicProfile(userId = "u_nova", username = "nova_zero", displayName = "Nova")
        val echo = PublicProfile(userId = "u_echo", username = "echo_beat", displayName = "Echo")
        val resolved = com.example.data.model.MentionParser.resolveMentionRecipients(
            text = text,
            profilesByUid = mapOf(nova.userId to nova, echo.userId to echo),
            senderUid = nova.userId
        )
        assertEquals(listOf("u_echo"), resolved.map { it.userId })
    }

    @Test
    fun showcaseCollabBounties_andGroupConversationHelpersWork() {
        val bountyRel = com.example.data.model.PublicReleaseItem(
            id = "rel_bounty",
            ownerId = "u1",
            title = "Glass Echo",
            collabBountyOpen = true,
            collabBountyTag = "Need live sax solo"
        )
        val closedRel = com.example.data.model.PublicReleaseItem(
            id = "rel_closed",
            ownerId = "u2",
            title = "Quiet Harbor",
            collabBountyOpen = false,
            collabBountyTag = ""
        )
        assertEquals("Need live sax solo", bountyRel.effectiveBountyTag())
        assertEquals("Open to Collab", closedRel.effectiveBountyTag())

        val filtered = com.example.ui.viewmodel.ShowcaseViewModel.filterAndSortReleases(
            list = listOf(bountyRel, closedRel),
            filter = com.example.data.model.ShowcaseFilter.COLLAB_BOUNTIES,
            sort = com.example.data.model.ShowcaseSortMode.RECENT,
            query = "sax",
            currentUserId = "u_me"
        )
        assertEquals(listOf("rel_bounty"), filtered.map { it.id })

        val group = ConversationItem(
            id = "grp_1",
            isGroup = true,
            groupName = "Night Studio",
            adminUid = "u1",
            participantUids = listOf("u1", "u2", "u3"),
            unreadByUids = listOf("u2", "u3"),
            requestStatus = RequestStatus.ACCEPTED.key
        )
        assertTrue(group.isGroupThread())
        assertEquals("Night Studio", group.titleForUser("u1"))
        assertTrue(group.isUnreadFor("u2"))
        assertFalse(group.isUnreadFor("u1"))
    }

    @Test
    fun lyricAnalyzer_numbersDuplicateSectionsInSongOrder() {
        val lyrics = """
            [Verse]
            First verse line
            [Chorus]
            Hook line
            [Verse]
            Second verse line
            [Verse]
            Third verse line
        """.trimIndent()
        val ordered = LyricAnalyzer.resolveOrderedSections(lyrics)
        assertEquals(
            listOf("Verse", "Chorus", "Verse 2", "Verse 3"),
            ordered.map { it.displayLabel }
        )
        assertEquals("Verse 4", LyricAnalyzer.nextStructureHeaderLabel(lyrics, "Verse"))
        assertEquals("Bridge", LyricAnalyzer.nextStructureHeaderLabel(lyrics, "Bridge"))
    }

    @Test
    fun songReference_groupsMultipleTracksFromSameAlbum() {
        val trackA = com.example.data.model.SongReference(
            id = "r1",
            title = "Blinding Lights",
            artist = "The Weeknd",
            albumName = "After Hours"
        )
        val trackB = com.example.data.model.SongReference(
            id = "r2",
            title = "Save Your Tears",
            artist = "The Weeknd",
            albumName = "After Hours (Deluxe)"
        )
        val otherAlbum = com.example.data.model.SongReference(
            id = "r3",
            title = "Starboy",
            artist = "The Weeknd",
            albumName = "Starboy"
        )
        assertEquals(trackA.groupKey(), trackB.groupKey())
        assertTrue(trackA.groupKey() != otherAlbum.groupKey())
    }

    @Test
    fun songReference_groupsFeaturedArtistsAcrossLongAlbumAndSupportsAtLeast50Slots() {
        assertTrue(com.example.data.model.SongReference.MAX_SONG_REFERENCES >= 50)
        val solo = com.example.data.model.SongReference(
            id = "s1",
            title = "Track One",
            artist = "Travis Scott",
            albumName = "UTOPIA"
        )
        val featComma = com.example.data.model.SongReference(
            id = "s2",
            title = "Track Two (feat. Drake)",
            artist = "Travis Scott, Drake",
            albumName = "UTOPIA"
        )
        val swappedCollab = com.example.data.model.SongReference(
            id = "s3",
            title = "Track Three",
            artist = "Playboi Carti & Travis Scott",
            albumName = "UTOPIA (Deluxe Edition)"
        )
        val extraTracks = (4..25).map { idx ->
            com.example.data.model.SongReference(
                id = "s$idx",
                title = "Track $idx",
                artist = if (idx % 2 == 0) "Travis Scott feat. Guest $idx" else "Travis Scott",
                albumName = "UTOPIA"
            )
        }
        val groups = com.example.data.model.SongReference.groupReferencesByAlbum(
            listOf(solo, featComma, swappedCollab) + extraTracks
        )
        assertEquals(1, groups.size)
        assertEquals(25, groups.first().size)
        assertEquals("Travis Scott", com.example.data.model.SongReference.pickGroupArtistLabel(groups.first()))
    }

    @Test
    fun collabRole_strictViewerAndCommenterPermissionsAndFxSpeedClamp() {
        val viewer = com.example.data.model.CollabRole.VIEWER
        assertTrue(viewer.canSendTeamChat)
        assertFalse(viewer.canComment)
        assertFalse(viewer.canUseSuggestions)
        assertFalse(viewer.canPinTeamMessages)
        assertFalse(viewer.canWriteLyricsAndNotes)

        val commenter = com.example.data.model.CollabRole.COMMENTER
        assertTrue(commenter.canSendTeamChat)
        assertTrue(commenter.canComment)
        assertTrue(commenter.canUseSuggestions)
        assertFalse(commenter.canPinTeamMessages)
        assertFalse(commenter.canWriteLyricsAndNotes)

        assertTrue(com.example.data.model.CollabRole.WRITER.canPinTeamMessages)
        assertTrue(com.example.data.model.CollabRole.ADMIN.canPinTeamMessages)
        assertTrue(com.example.data.model.CollabRole.HOST.canPinTeamMessages)

        assertEquals(1.0f, UserSettings().clampedFxSpeed(), 0.001f)
        assertEquals(0.25f, UserSettings(fxSpeed = 0.01).clampedFxSpeed(), 0.001f)
        assertEquals(3.0f, UserSettings(fxSpeed = 10.0).clampedFxSpeed(), 0.001f)
    }

    @Test
    fun metronomeEngine_concertPitchTuningAndExactBeatSamplesAreCalibrated() {
        assertEquals(880.0, com.example.audio.MetronomeEngine.ACCENT_FREQ_HZ, 0.01)
        assertEquals(659.255, com.example.audio.MetronomeEngine.NORMAL_FREQ_HZ, 0.02)

        // At 120 BPM & 44100 Hz, each beat is exactly 0.5 seconds = 22050.0 samples
        assertEquals(22050.0, com.example.audio.MetronomeEngine.exactSamplesPerBeat(120, 44100), 0.0001)
        assertEquals(44100.0, com.example.audio.MetronomeEngine.exactSamplesPerBeat(60, 44100), 0.0001)

        val accentPcm = com.example.audio.MetronomeEngine.generateClickPcm(
            freqHz = com.example.audio.MetronomeEngine.ACCENT_FREQ_HZ
        )
        assertTrue(accentPcm.isNotEmpty())
        assertEquals(0, accentPcm.first().toInt())
        assertEquals(0, accentPcm.last().toInt())
        assertTrue(accentPcm.maxOf { kotlin.math.abs(it.toInt()) } > 10000)
    }

    @Test
    fun voiceMemoTrimMath_formatsParsesAndClampsStepAdjustments() {
        assertEquals("12.34", com.example.ui.components.VoiceMemoTrimMath.formatSecondsHundredths(12340L))
        assertEquals(12340L, com.example.ui.components.VoiceMemoTrimMath.parseSecondsToMs("12.34"))
        assertNull(com.example.ui.components.VoiceMemoTrimMath.parseSecondsToMs("abc"))

        val totalMs = 10_000L
        // Pushing start past end pushes end forward to maintain MIN_SPAN_MS (300ms)
        val (clampedStart, pushedEnd) = com.example.ui.components.VoiceMemoTrimMath.clampStartMs(
            candidateMs = 4950L,
            currentEndMs = 5000L,
            totalDurationMs = totalMs
        )
        assertEquals(4950L, clampedStart)
        assertEquals(5250L, pushedEnd)

        // Pulling end below start + 300ms shifts start earlier to maintain MIN_SPAN_MS
        val (shiftedStart, clampedEnd) = com.example.ui.components.VoiceMemoTrimMath.clampEndMs(
            candidateMs = 1100L,
            currentStartMs = 1000L,
            totalDurationMs = totalMs
        )
        assertEquals(800L, shiftedStart)
        assertEquals(1100L, clampedEnd)

        // Granular step deltas (-1s, -0.1s, -0.01s, +0.01s, +0.1s, +1s)
        val (nudgedStart, afterStartEnd) = com.example.ui.components.VoiceMemoTrimMath.clampStartMs(
            candidateMs = 2000L + 10L,
            currentEndMs = 6000L,
            totalDurationMs = totalMs
        )
        assertEquals("2.01", com.example.ui.components.VoiceMemoTrimMath.formatSecondsHundredths(nudgedStart))
        val (_, nudgedEnd) = com.example.ui.components.VoiceMemoTrimMath.clampEndMs(
            candidateMs = afterStartEnd - 100L,
            currentStartMs = nudgedStart,
            totalDurationMs = totalMs
        )
        assertEquals("5.90", com.example.ui.components.VoiceMemoTrimMath.formatSecondsHundredths(nudgedEnd))
    }

    @Test
    fun songReferenceService_deduplicatesAndPrioritizesStandardAlbumOverSingleAndCompilation() {
        val candidates = listOf(
            com.example.data.dictionary.SongReferenceService.CatalogTrackCandidate(
                source = "itunes",
                title = "Blinding Lights",
                artist = "The Weeknd",
                albumName = "Blinding Lights - Single",
                previewUrl = "https://example.com/single.m4a",
                trackCount = 1,
                collectionType = "single"
            ),
            com.example.data.dictionary.SongReferenceService.CatalogTrackCandidate(
                source = "deezer",
                title = "Blinding Lights",
                artist = "The Weeknd",
                albumName = "Greatest Hits",
                previewUrl = "https://example.com/hits.mp3",
                trackCount = 20,
                collectionType = "compilation"
            ),
            com.example.data.dictionary.SongReferenceService.CatalogTrackCandidate(
                source = "itunes",
                title = "Blinding Lights",
                artist = "The Weeknd",
                albumName = "After Hours (Deluxe)",
                previewUrl = "https://example.com/deluxe.m4a",
                trackCount = 17,
                collectionType = "album"
            ),
            com.example.data.dictionary.SongReferenceService.CatalogTrackCandidate(
                source = "itunes",
                title = "Blinding Lights",
                artist = "The Weeknd",
                albumName = "After Hours",
                previewUrl = "",
                trackCount = 14,
                collectionType = "album"
            ),
            com.example.data.dictionary.SongReferenceService.CatalogTrackCandidate(
                source = "deezer",
                title = "Blinding Lights",
                artist = "The Weeknd",
                albumName = "After Hours",
                previewUrl = "https://example.com/album.mp3",
                trackCount = 14,
                collectionType = "album"
            )
        )

        val deduped = com.example.data.dictionary.SongReferenceService.deduplicateCatalogCandidates(
            candidates = candidates,
            targetTitle = "Blinding Lights",
            targetArtist = "The Weeknd"
        )

        // Canonical album entries (including Deluxe) collapse into 1 studio album entry with previewUrl preserved,
        // filtering out single and compilation duplicates when a standard studio album exists
        assertEquals(1, deduped.size)
        val winner = deduped.first()
        assertEquals("After Hours", winner.albumName)
        assertEquals("https://example.com/album.mp3", winner.previewUrl)

        // Also verify secondary album vs compilation vs single ranking when albums differ
        val distinctReleaseCandidates = listOf(
            com.example.data.dictionary.SongReferenceService.CatalogTrackCandidate(
                source = "itunes",
                title = "Midnight Signal",
                artist = "Nova Zero",
                albumName = "Midnight Signal - Single",
                previewUrl = "https://example.com/single.m4a",
                trackCount = 1,
                collectionType = "single"
            ),
            com.example.data.dictionary.SongReferenceService.CatalogTrackCandidate(
                source = "deezer",
                title = "Midnight Signal",
                artist = "Nova Zero",
                albumName = "Best of Nova Zero",
                previewUrl = "https://example.com/comp.mp3",
                trackCount = 18,
                collectionType = "compilation"
            ),
            com.example.data.dictionary.SongReferenceService.CatalogTrackCandidate(
                source = "deezer",
                title = "Midnight Signal (Remix)",
                artist = "Nova Zero",
                albumName = "Midnight Signal (Remix) - Single",
                previewUrl = "https://example.com/remix.mp3",
                trackCount = 1,
                collectionType = "single",
                isExplicitLiveOrRemix = true
            )
        )
        val fallbackDeduped = com.example.data.dictionary.SongReferenceService.deduplicateCatalogCandidates(
            candidates = distinctReleaseCandidates,
            targetTitle = "Midnight Signal",
            targetArtist = "Nova Zero"
        )
        assertEquals("Best of Nova Zero", fallbackDeduped.first().albumName)
        assertTrue(
            fallbackDeduped.indexOfFirst { it.albumName.contains("Single") && !it.isExplicitLiveOrRemix } <
                fallbackDeduped.indexOfFirst { it.isExplicitLiveOrRemix }
        )
    }
}




