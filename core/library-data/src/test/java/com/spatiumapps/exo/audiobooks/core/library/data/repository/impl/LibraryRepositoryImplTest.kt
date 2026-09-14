package com.spatiumapps.exo.audiobooks.core.library.data.repository.impl

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.spatiumapps.exo.audiobooks.core.database.ExoAudiobooksDatabase
import com.spatiumapps.exo.audiobooks.core.model.Audiobook
import com.spatiumapps.exo.audiobooks.core.model.AudiobookPlaybackPreferences
import com.spatiumapps.exo.audiobooks.core.model.Chapter
import com.spatiumapps.exo.audiobooks.core.model.ListeningProgress
import com.spatiumapps.exo.audiobooks.core.model.PlaybackPositionFormat
import com.spatiumapps.exo.audiobooks.core.storage.LibraryScanner
import com.spatiumapps.exo.audiobooks.core.storage.ScanInput
import com.spatiumapps.exo.audiobooks.core.storage.ScanResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LibraryRepositoryImplTest {
    private lateinit var database: ExoAudiobooksDatabase
    private lateinit var fakeScanner: FakeScanner
    private lateinit var repository: LibraryRepositoryImpl

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    ExoAudiobooksDatabase::class.java,
                ).allowMainThreadQueries()
                .build()

        fakeScanner = FakeScanner()
        repository =
            LibraryRepositoryImpl(
                database = database,
                audiobookDao = database.audiobookDao(),
                audiobookPlaybackPreferencesDao = database.audiobookPlaybackPreferencesDao(),
                chapterDao = database.chapterDao(),
                playbackProgressDao = database.playbackProgressDao(),
                libraryRootDao = database.libraryRootDao(),
                libraryScanner = fakeScanner,
            )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `scanAndPersist inserts and observes library items`() =
        runBlocking {
            fakeScanner.nextResult =
                scanResult(
                    books =
                        listOf(
                            book(
                                id = "book-1",
                                title = "Book One",
                                chapters = listOf(chapter("chapter-1"), chapter("chapter-2")),
                            ),
                            book(
                                id = "book-2",
                                title = "Book Two",
                                chapters = listOf(chapter("chapter-3")),
                            ),
                        ),
                )

            repository.scanAndPersist(listOf("content://root/a"))

            val libraryItems = repository.observeLibrary().first()
            assertEquals(2, libraryItems.size)
            assertEquals("Book One", libraryItems[0].title)
            assertEquals("Book Two", libraryItems[1].title)
        }

    @Test
    fun `scanAndPersist requests embedded audiobook chapters`() =
        runBlocking {
            repository.scanAndPersist(listOf("content://root/a"))

            assertEquals(true, fakeScanner.lastInput?.extractEmbeddedChapters)
        }

    @Test
    fun `scanAndPersist removes stale chapters for scanned books`() =
        runBlocking {
            fakeScanner.nextResult =
                scanResult(
                    books =
                        listOf(
                            book(
                                id = "book-1",
                                title = "Book One",
                                chapters = listOf(chapter("chapter-1"), chapter("chapter-2")),
                            ),
                        ),
                )
            repository.scanAndPersist(listOf("content://root/a"))

            fakeScanner.nextResult =
                scanResult(
                    books =
                        listOf(
                            book(
                                id = "book-1",
                                title = "Book One",
                                chapters = listOf(chapter("chapter-1")),
                            ),
                        ),
                )
            repository.scanAndPersist(listOf("content://root/a"))

            val remaining = database.chapterDao().getChaptersForBook("book-1")
            assertEquals(1, remaining.size)
            assertEquals("chapter-1", remaining.first().id)
        }

    @Test
    fun `scanAndPersist updates existing root timestamp and inserts missing roots`() =
        runBlocking {
            repository.saveLibraryRoot("content://root/existing", "Existing")

            fakeScanner.nextResult =
                scanResult(
                    books = listOf(book(id = "book-1", title = "Book One", chapters = listOf(chapter("chapter-1")))),
                )

            repository.scanAndPersist(
                roots = listOf("content://root/existing", "content://root/new"),
            )

            val roots =
                database
                    .libraryRootDao()
                    .observeAll()
                    .first()
                    .associateBy { it.rootUri }
            assertEquals(2, roots.size)
            assertNotNull(roots["content://root/existing"]?.lastScannedAtEpochMs)
            assertNotNull(roots["content://root/new"]?.lastScannedAtEpochMs)
        }

    @Test
    fun `scanAndPersist deletes books when next scan returns zero books`() =
        runBlocking {
            fakeScanner.nextResult =
                scanResult(
                    books =
                        listOf(
                            book(
                                id = "content://root/a/book-1",
                                title = "Book One",
                                chapters = listOf(chapter("chapter-1")),
                            ),
                        ),
                )
            repository.scanAndPersist(listOf("content://root/a"))
            assertEquals(1, repository.observeLibrary().first().size)

            fakeScanner.nextResult = scanResult(books = emptyList())
            repository.scanAndPersist(listOf("content://root/a"))

            val remaining = repository.observeLibrary().first()
            assertEquals(0, remaining.size)
        }

    @Test
    fun `scanAndPersist only removes books within scanned roots`() =
        runBlocking {
            // Seed books in two different roots
            fakeScanner.nextResult =
                scanResult(
                    books =
                        listOf(
                            book(
                                id = "content://root/a/book-1",
                                title = "Book One",
                                chapters = listOf(chapter("chapter-1")),
                            ),
                        ),
                )
            repository.scanAndPersist(listOf("content://root/a"))

            fakeScanner.nextResult =
                scanResult(
                    books =
                        listOf(
                            book(
                                id = "content://root/b/book-2",
                                title = "Book Two",
                                chapters = listOf(chapter("chapter-2")),
                            ),
                        ),
                )
            repository.scanAndPersist(listOf("content://root/b"))

            assertEquals(2, repository.observeLibrary().first().size)

            // Scan root/a again, but this time it's empty
            fakeScanner.nextResult = scanResult(books = emptyList())
            repository.scanAndPersist(listOf("content://root/a"))

            val remaining = repository.observeLibrary().first()
            assertEquals(1, remaining.size)
            assertEquals("Book Two", remaining.first().title)
        }

    @Test
    fun `scanAndPersist with empty roots preserves library`() =
        runBlocking {
            fakeScanner.nextResult =
                scanResult(
                    books =
                        listOf(
                            book(
                                id = "content://root/a/book-1",
                                title = "Book One",
                                chapters = listOf(chapter("chapter-1")),
                            ),
                        ),
                )
            repository.scanAndPersist(listOf("content://root/a"))
            assertEquals(1, repository.observeLibrary().first().size)

            // Scanning with empty roots list should do nothing to the database
            fakeScanner.nextResult = scanResult(books = emptyList())
            val result = repository.scanAndPersist(emptyList())

            assertEquals(0, result.books.size)
            assertEquals(1, repository.observeLibrary().first().size)
        }

    @Test
    fun `scanAndPersist sets metadata sources to SCAN`() =
        runBlocking {
            fakeScanner.nextResult =
                scanResult(
                    books =
                        listOf(
                            book(
                                id = "book-1",
                                title = "Book One",
                                chapters = listOf(chapter("chapter-1")),
                            ),
                        ),
                )

            repository.scanAndPersist(listOf("content://root/a"))

            val entity =
                database
                    .audiobookDao()
                    .observeAll()
                    .first()
                    .first()
            assertEquals("SCAN", entity.titleSource)
            assertEquals("SCAN", entity.authorSource)
        }

    @Test
    fun `observeAudiobookDetails preserves chapter sourceUri for playback`() =
        runBlocking {
            val sourceUri =
                "content://com.android.externalstorage.documents/tree/primary%3AAudiobooks/document" +
                    "/primary%3AAudiobooks%2FBook%2F01.mp3"
            val book =
                Audiobook(
                    id = "book-1",
                    title = "Book One",
                    author = "Author",
                    totalDurationMs = 1000L,
                    chapters =
                        listOf(
                            Chapter(
                                id = "chapter-1",
                                title = "Chapter 1",
                                sourceUri = sourceUri,
                                startPositionMs = 0L,
                                durationMs = 1000L,
                                trackNumber = 1,
                            ),
                        ),
                )
            fakeScanner.nextResult = scanResult(books = listOf(book))
            repository.scanAndPersist(listOf("content://root/a"))

            val loaded = repository.observeAudiobookDetails("book-1").first()
            assertEquals(sourceUri, loaded?.chapters?.firstOrNull()?.sourceUri)
            assertEquals(0L, loaded?.chapters?.firstOrNull()?.startPositionMs)
        }

    @Test
    fun `observeAudiobookDetails orders chapters by embedded start position`() =
        runBlocking {
            val sourceUri = "content://library/book.m4b"
            val book =
                Audiobook(
                    id = "book-1",
                    title = "Book One",
                    author = "Author",
                    totalDurationMs = 30_000L,
                    chapters =
                        listOf(
                            Chapter(
                                id = "chapter-3",
                                title = "Chapter 3",
                                sourceUri = sourceUri,
                                startPositionMs = 20_000L,
                                durationMs = 10_000L,
                                trackNumber = 3,
                            ),
                            Chapter(
                                id = "chapter-1",
                                title = "Chapter 1",
                                sourceUri = sourceUri,
                                startPositionMs = 0L,
                                durationMs = 10_000L,
                                trackNumber = 1,
                            ),
                            Chapter(
                                id = "chapter-2",
                                title = "Chapter 2",
                                sourceUri = sourceUri,
                                startPositionMs = 10_000L,
                                durationMs = 10_000L,
                                trackNumber = 2,
                            ),
                        ),
                )
            fakeScanner.nextResult = scanResult(books = listOf(book))
            repository.scanAndPersist(listOf("content://root/a"))

            val loaded = repository.observeAudiobookDetails("book-1").first()

            assertEquals(
                listOf("chapter-1", "chapter-2", "chapter-3"),
                loaded?.chapters?.map { it.id },
            )
        }

    @Test
    fun `observeAudiobookDetails orders multi file chapters by disc track pattern`() =
        runBlocking {
            val book =
                Audiobook(
                    id = "book-1",
                    title = "Book One",
                    author = "Author",
                    totalDurationMs = 30_000L,
                    chapters =
                        listOf(
                            Chapter(
                                id = "chapter-8",
                                title = "D8T12",
                                sourceUri = "content://library/D8T12.mp3",
                                startPositionMs = 0L,
                                durationMs = 10_000L,
                                trackNumber = null,
                            ),
                            Chapter(
                                id = "chapter-1",
                                title = "D1T01",
                                sourceUri = "content://library/D1T01.mp3",
                                startPositionMs = 0L,
                                durationMs = 10_000L,
                                trackNumber = null,
                            ),
                            Chapter(
                                id = "chapter-10",
                                title = "D10T01",
                                sourceUri = "content://library/D10T01.mp3",
                                startPositionMs = 0L,
                                durationMs = 10_000L,
                                trackNumber = null,
                            ),
                        ),
                )
            fakeScanner.nextResult = scanResult(books = listOf(book))
            repository.scanAndPersist(listOf("content://root/a"))

            val loaded = repository.observeAudiobookDetails("book-1").first()

            assertEquals(
                listOf("chapter-1", "chapter-8", "chapter-10"),
                loaded?.chapters?.map { it.id },
            )
        }

    @Test
    fun `saveProgress persists and can be read back for same book`() =
        runBlocking {
            seedBook("book-1", "Book One")

            val progress =
                ListeningProgress(
                    audiobookId = "book-1",
                    chapterId = "chapter-1",
                    positionMs = 42_000L,
                    updatedAtEpochMs = 123_456L,
                )

            repository.saveProgress(progress, isCompleted = false, playbackSpeed = 1.25f)

            val loaded = repository.getProgress("book-1")
            assertNotNull(loaded)
            assertEquals("book-1", loaded?.audiobookId)
            assertEquals("chapter-1", loaded?.chapterId)
            assertEquals(42_000L, loaded?.positionMs)
            assertEquals(123_456L, loaded?.updatedAtEpochMs)
            assertEquals(PlaybackPositionFormat.BOOK_RELATIVE, loaded?.positionFormat)
        }

    @Test
    fun `observeLibrary distinguishes saved zero position from new book`() =
        runBlocking {
            seedBook("book-1", "Book One")
            repository.saveProgress(
                ListeningProgress(
                    audiobookId = "book-1",
                    chapterId = "chapter-1",
                    positionMs = 0L,
                    updatedAtEpochMs = 100L,
                ),
            )

            val item = repository.observeLibrary().first().single()

            assertEquals(true, item.hasProgress)
            assertEquals(0L, item.positionMs)
        }

    @Test
    fun `observeLibrary exposes completed playback status`() =
        runBlocking {
            seedBook("book-1", "Book One")
            repository.saveProgress(
                progress =
                    ListeningProgress(
                        audiobookId = "book-1",
                        chapterId = "chapter-1",
                        positionMs = 42_000L,
                        updatedAtEpochMs = 100L,
                    ),
                isCompleted = true,
            )

            val item = repository.observeLibrary().first().single()

            assertEquals(true, item.hasProgress)
            assertEquals(true, item.isCompleted)
        }

    @Test
    fun `getProgress returns only associated book progress`() =
        runBlocking {
            seedBooks(
                book(id = "book-1", title = "Book One", chapters = listOf(chapter("book-1-chapter-1"))),
                book(id = "book-2", title = "Book Two", chapters = listOf(chapter("book-2-chapter-1"))),
            )

            repository.saveProgress(
                ListeningProgress(
                    audiobookId = "book-1",
                    chapterId = "chapter-1",
                    positionMs = 11_000L,
                    updatedAtEpochMs = 100L,
                ),
            )
            repository.saveProgress(
                ListeningProgress(
                    audiobookId = "book-2",
                    chapterId = "chapter-2",
                    positionMs = 22_000L,
                    updatedAtEpochMs = 200L,
                ),
            )

            val book1 = repository.getProgress("book-1")
            val book2 = repository.getProgress("book-2")

            assertEquals("book-1", book1?.audiobookId)
            assertEquals(11_000L, book1?.positionMs)
            assertEquals("book-2", book2?.audiobookId)
            assertEquals(22_000L, book2?.positionMs)
        }

    @Test
    fun `save and clear audiobook playback preferences persists override by book`() =
        runBlocking {
            seedBook("book-1", "Book One")

            repository.saveAudiobookPlaybackPreferences(
                AudiobookPlaybackPreferences(
                    audiobookId = "book-1",
                    playbackSpeed = 1.5f,
                ),
            )

            val saved = repository.observeAudiobookPlaybackPreferences("book-1").first()
            assertEquals("book-1", saved?.audiobookId)
            assertEquals(1.5f, saved?.playbackSpeed)

            repository.clearAudiobookPlaybackPreferences("book-1")

            val cleared = repository.observeAudiobookPlaybackPreferences("book-1").first()
            assertEquals(null, cleared)
        }

    private fun scanResult(books: List<Audiobook>): ScanResult {
        val chapterCount = books.sumOf { it.chapters.size }
        return ScanResult(
            books = books,
            scannedFileCount = chapterCount,
            skippedFileCount = 0,
            errors = emptyList(),
        )
    }

    private fun book(
        id: String,
        title: String,
        chapters: List<Chapter>,
    ): Audiobook =
        Audiobook(
            id = id,
            title = title,
            author = "Author",
            totalDurationMs = chapters.sumOf { it.durationMs },
            chapters = chapters,
        )

    private fun chapter(id: String): Chapter =
        Chapter(
            id = id,
            title = id,
            sourceUri = "content://chapter/$id",
            startPositionMs = 0L,
            durationMs = 1000L,
            trackNumber = 1,
        )

    private suspend fun seedBook(
        id: String,
        title: String,
    ) {
        seedBooks(
            book(
                id = id,
                title = title,
                chapters = listOf(chapter("$id-chapter-1")),
            ),
        )
    }

    private suspend fun seedBooks(vararg books: Audiobook) {
        fakeScanner.nextResult =
            scanResult(
                books = books.toList(),
            )
        repository.scanAndPersist(listOf("content://root/seed"))
    }
}

private class FakeScanner : LibraryScanner {
    var nextResult: ScanResult = ScanResult(emptyList(), 0, 0, emptyList())
    var lastInput: ScanInput? = null

    override suspend fun scan(input: ScanInput): ScanResult {
        lastInput = input
        return nextResult
    }
}
