package com.example

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.AppDatabase
import com.example.data.model.RunningShoe
import com.example.data.repository.GymHistoryRepository
import com.example.ui.viewmodel.MainViewModel
import com.example.utils.AppBackupManager
import com.example.utils.JsonUtils
import com.squareup.moshi.Types
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RunningShoesEmptyInitTest {

    private lateinit var app: Application
    private lateinit var appPrefs: SharedPreferences
    private val activeStores = mutableListOf<ViewModelStore>()
    private val tempFiles = mutableListOf<File>()

    @Before
    fun setUp() = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        appPrefs = app.getSharedPreferences("max_performance_prefs", Context.MODE_PRIVATE)
        appPrefs.edit().clear().commit()
        GymHistoryRepository.resetForTesting()
        val db = AppDatabase.getDatabase(app)
        db.runningSessionDao().clearAllRunningSessions()
        db.workoutSessionDao().clearAll()
    }

    @After
    fun tearDown() = runBlocking {
        activeStores.forEach { runCatching { it.clear() } }
        activeStores.clear()
        tempFiles.forEach { runCatching { it.delete() } }
        tempFiles.clear()
        appPrefs.edit().clear().commit()
        GymHistoryRepository.resetForTesting()
        val db = AppDatabase.getDatabase(app)
        db.runningSessionDao().clearAllRunningSessions()
        db.workoutSessionDao().clearAll()
    }

    private fun createViewModel(): MainViewModel {
        val store = ViewModelStore()
        activeStores.add(store)
        return ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory(app)
        )[MainViewModel::class.java]
    }

    @Test
    fun cleanInstallStartsWithZeroShoesAndPersistsInitializedFlag() {
        assertTrue(appPrefs.all.isEmpty())

        val vm = createViewModel()

        assertTrue(
            "Clean install must start with 0 running shoes",
            vm.runningShoes.value.isEmpty()
        )
        assertTrue(
            "running_shoes_initialized flag must be persisted",
            appPrefs.getBoolean("running_shoes_initialized", false)
        )
        assertEquals("[]", appPrefs.getString("running_shoes_json", null))
    }

    @Test
    fun deletingLastShoeNeverResurrectsMocksOnReinit() {
        val vm1 = createViewModel()
        assertEquals(0, vm1.runningShoes.value.size)

        val customShoe = RunningShoe(
            id = "custom_shoe_1",
            name = "Superblast 2",
            brand = "Asics",
            initialDistanceKm = 15f,
            totalDistanceKm = 15f,
            maxDistanceKm = 700f,
            isDefault = true
        )
        vm1.addRunningShoe(customShoe)
        assertEquals(1, vm1.runningShoes.value.size)
        assertEquals("custom_shoe_1", vm1.runningShoes.value.first().id)

        vm1.deleteRunningShoe("custom_shoe_1")
        assertTrue(vm1.runningShoes.value.isEmpty())

        // Recreate ViewModel to simulate cold restart of the app
        val vm2 = createViewModel()
        assertTrue(
            "Mocked shoes must never reappear after deleting the last user shoe",
            vm2.runningShoes.value.isEmpty()
        )
        assertTrue(appPrefs.getBoolean("running_shoes_initialized", false))
    }

    @Test
    fun existingInstallWithSavedShoesPreservesThemUntouched() {
        val existingShoes = listOf(
            RunningShoe(
                id = "legacy_shoe_a",
                name = "Mach 6",
                brand = "Hoka",
                initialDistanceKm = 120f,
                totalDistanceKm = 120f,
                maxDistanceKm = 650f,
                isDefault = true
            ),
            RunningShoe(
                id = "legacy_shoe_b",
                name = "Triumph 22",
                brand = "Saucony",
                initialDistanceKm = 40f,
                totalDistanceKm = 40f,
                maxDistanceKm = 800f,
                isDefault = false
            )
        )
        val type = Types.newParameterizedType(List::class.java, RunningShoe::class.java)
        val adapter = JsonUtils.moshi.adapter<List<RunningShoe>>(type)
        // Simulate legacy install with saved running_shoes_json even without initialized flag
        appPrefs.edit()
            .putString("running_shoes_json", adapter.toJson(existingShoes))
            .remove("running_shoes_initialized")
            .commit()

        val vm = createViewModel()

        assertEquals(2, vm.runningShoes.value.size)
        assertEquals(listOf("legacy_shoe_a", "legacy_shoe_b"), vm.runningShoes.value.map { it.id })
        assertEquals(120f, vm.runningShoes.value[0].initialDistanceKm, 0.01f)
        assertTrue(appPrefs.getBoolean("running_shoes_initialized", false))
    }

    @Test
    fun backupExportAndRestoreHandlesShoesAndEmptyShoeListWithoutMockResurrection() = runBlocking {
        // Part 1: Backup and restore with 2 custom shoes
        val vmSource = createViewModel()
        vmSource.addRunningShoe(
            RunningShoe(
                id = "backup_shoe_1",
                name = "Vaporfly 3",
                brand = "Nike",
                initialDistanceKm = 50f,
                totalDistanceKm = 50f,
                maxDistanceKm = 450f,
                isDefault = true
            )
        )
        vmSource.addRunningShoe(
            RunningShoe(
                id = "backup_shoe_2",
                name = "Boston 12",
                brand = "Adidas",
                initialDistanceKm = 80f,
                totalDistanceKm = 80f,
                maxDistanceKm = 700f,
                isDefault = false
            )
        )

        val payloadWithShoes = AppBackupManager.buildBackupPayload(app)
        assertEquals(2, payloadWithShoes.runningShoes.size)
        val backupFileWithShoes = File.createTempFile("shoes_backup_", ".json", app.cacheDir)
        tempFiles.add(backupFileWithShoes)
        backupFileWithShoes.writeText(AppBackupManager.serializeBackup(payloadWithShoes), Charsets.UTF_8)

        // Wipe local prefs to simulate fresh device restore
        appPrefs.edit().clear().commit()
        val vmRestored = createViewModel()
        assertTrue(vmRestored.runningShoes.value.isEmpty())

        var callbackInvoked = false
        val restoreResult = AppBackupManager.importBackupFromUri(
            context = app,
            uri = Uri.fromFile(backupFileWithShoes),
            onRunningShoesRestored = {
                callbackInvoked = true
                vmRestored.reloadRunningShoesFromPrefs()
            }
        )
        assertTrue("Restore with shoes must succeed", restoreResult.isSuccess)
        assertEquals(2, restoreResult.getOrNull()?.runningShoesCount)
        assertTrue("onRunningShoesRestored callback must be invoked", callbackInvoked)
        assertEquals(2, vmRestored.runningShoes.value.size)
        assertEquals(
            setOf("backup_shoe_1", "backup_shoe_2"),
            vmRestored.runningShoes.value.map { it.id }.toSet()
        )

        // Part 2: Backup and restore with 0 shoes on clean install must NOT resurrect mocks
        appPrefs.edit().clear().commit()
        val emptyPayload = AppBackupManager.buildBackupPayload(app)
        assertTrue(emptyPayload.runningShoes.isEmpty())
        val emptyBackupFile = File.createTempFile("empty_shoes_backup_", ".json", app.cacheDir)
        tempFiles.add(emptyBackupFile)
        emptyBackupFile.writeText(AppBackupManager.serializeBackup(emptyPayload), Charsets.UTF_8)

        appPrefs.edit().clear().commit()
        val emptyRestoreResult = AppBackupManager.importBackupFromUri(
            context = app,
            uri = Uri.fromFile(emptyBackupFile)
        )
        assertTrue("Restore with 0 shoes must succeed", emptyRestoreResult.isSuccess)
        assertEquals(0, emptyRestoreResult.getOrNull()?.runningShoesCount)

        val vmAfterEmptyRestore = createViewModel()
        assertTrue(
            "Restoring a 0-shoe backup on a clean install must keep 0 shoes without mocks",
            vmAfterEmptyRestore.runningShoes.value.isEmpty()
        )
        assertTrue(appPrefs.getBoolean("running_shoes_initialized", false))
    }
}
