package com.shizq.bika.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.shizq.bika.R
import com.shizq.bika.navigation.AuthenticationRoute
import com.shizq.bika.navigation.authenticationSection

/**
 * Bika's own authentication flow, hosted as an overlay instead of as part of
 * the full Bika source tab. Leaving this overlay never leaves the unified app,
 * and a successful login goes straight back to the page that asked for it.
 */
@Composable
internal fun BikaLoginOverlay(
    appState: AppState,
    onCancel: () -> Unit,
    onLoginSuccess: () -> Unit,
    usePredictiveBack: Boolean = false,
) {
    val navigator = appState.navigator
    val atLoginRoot = navigator.authenticationBackStack.size <= 1
    // NavDisplay handles the register -> login transition. Only back on the
    // login root closes the overlay.
    BackHandler(enabled = atLoginRoot) { onCancel() }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            NavDisplay(
                backStack = navigator.authenticationBackStack,
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
                entryProvider = entryProvider {
                    authenticationSection(
                        navigateToRegister = {
                            navigator.navigate(AuthenticationRoute.RegisterRoute)
                        },
                        onBackClick = navigator::goBackAuthentication,
                        useAnimation = usePredictiveBack,
                        onLoginSuccess = onLoginSuccess,
                    )
                },
            )
            if (atLoginRoot) {
                // The upstream login screen has no visible back affordance.
                // Registration has its own top bar, so only show this at root.
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(start = 4.dp, top = 4.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = "返回",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
