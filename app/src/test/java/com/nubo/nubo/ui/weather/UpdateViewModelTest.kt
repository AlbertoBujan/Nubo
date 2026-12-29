package com.nubo.nubo.ui.weather

import com.nubo.nubo.data.remote.AvailableUpdate
import com.nubo.nubo.data.remote.UpdateService.UpdateCheck
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateViewModelTest {

    private val update = AvailableUpdate("9.9.9", "https://example.com/nubo.apk")
    private var answer: UpdateCheck = UpdateCheck.Available(update)
    private var checks = 0
    private var startup = CompletableDeferred(Unit)
    private var downloads = 0
    private var report: (Float) -> Unit = {}
    private val download = CompletableDeferred<Boolean>()

    private fun open() = UpdateViewModel(
        check = { if (checks++ == 0) startup.await(); answer },
        install = { _, onProgress ->
            downloads++
            report = onProgress
            download.await()
        },
    )

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `lo que se deja para mas tarde no vuelve solo`() {
        val vm = open()
        assertEquals(update, vm.uiState.value.available)

        vm.postpone()
        assertEquals(UpdateUiState(), vm.uiState.value)
        assertEquals(1, checks)
    }

    @Test
    fun `una comprobacion de arranque lenta no repite lo que se dejo para mas tarde`() {
        startup = CompletableDeferred()
        val vm = open()
        vm.checkNow()
        vm.postpone()
        startup.complete(Unit)

        assertEquals(UpdateUiState(), vm.uiState.value)
    }

    @Test
    fun `la descarga lleva su progreso y no se puede cerrar ni repetir`() {
        val vm = open()
        vm.install()
        report(0.4f)
        vm.install()
        vm.postpone()

        assertEquals(0.4f, vm.uiState.value.progress)
        assertEquals(update, vm.uiState.value.available)
        assertEquals(1, downloads)

        download.complete(true)
        assertEquals(UpdateUiState(), vm.uiState.value)
    }

    @Test
    fun `si la descarga falla se vuelve a ofrecer`() {
        val vm = open()
        vm.install()
        download.complete(false)

        assertEquals(UpdateUiState(available = update), vm.uiState.value)
    }

    @Test
    fun `solo la comprobacion manual dice que no hay novedades`() {
        answer = UpdateCheck.UpToDate
        val vm = open()
        assertNull(vm.uiState.value.manualResult)

        vm.checkNow()
        assertEquals(UpdateCheck.UpToDate, vm.uiState.value.manualResult)
        vm.dismissResult()
        assertEquals(UpdateUiState(), vm.uiState.value)
    }
}
