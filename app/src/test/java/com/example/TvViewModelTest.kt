package com.example

import com.example.tv.NavigationMode
import com.example.tv.TvBrowserUiState
import com.example.tv.TvViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TvViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state targets zivarnet home url in smart dpad mode`() {
        val vm = TvViewModel()
        val state = vm.uiState.value
        assertEquals(TvBrowserUiState.HOME_URL, state.currentUrl)
        assertEquals(NavigationMode.DPAD_SMART, state.navigationMode)
        assertTrue(state.isLoading)
    }

    @Test
    fun `toggleNavigationMode switches between dpad and virtual cursor with toast`() {
        val vm = TvViewModel()
        vm.toggleNavigationMode()
        assertEquals(NavigationMode.VIRTUAL_CURSOR, vm.uiState.value.navigationMode)
        assertEquals(R.string.mode_cursor_active, vm.uiState.value.modeToastMessageRes)

        vm.toggleNavigationMode()
        assertEquals(NavigationMode.DPAD_SMART, vm.uiState.value.navigationMode)
        assertEquals(R.string.mode_dpad_active, vm.uiState.value.modeToastMessageRes)
    }

    @Test
    fun `moveCursor clamps coordinates inside viewport bounds`() {
        val vm = TvViewModel()
        vm.moveCursor(-5f, 5f)
        assertEquals(0.01f, vm.uiState.value.cursorX, 0.0001f)
        assertEquals(0.99f, vm.uiState.value.cursorY, 0.0001f)
    }

    @Test
    fun `error and reload clear error state properly`() {
        val vm = TvViewModel()
        vm.onPageError("ERR_INTERNET_DISCONNECTED")
        assertNotNull(vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.isLoading)

        vm.clearError()
        assertNull(vm.uiState.value.errorMessage)
        assertTrue(vm.uiState.value.isLoading)
    }
}
