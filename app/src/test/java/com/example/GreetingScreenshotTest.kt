package com.example

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.example.ui.components.LiveBalancesCard
import com.example.ui.theme.OistarsBillingTheme
import com.example.util.BalanceSourceResult
import com.example.util.BalancesSnapshot
import com.example.util.CurrencyBalance
import com.example.util.IngAccountBalance
import com.example.util.StripeAccountBalance
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class GreetingScreenshotTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun live_balances_card_screenshot() {
    val snapshot = BalancesSnapshot(
      fetchedAt = "2027-01-01T14:30:00.000Z",
      stripe = BalanceSourceResult(
        ok = true,
        accounts = listOf(
          StripeAccountBalance(
            account = "platform",
            livemode = false,
            available = listOf(CurrencyBalance(154250L, "EUR")),
            pending = listOf(CurrencyBalance(32000L, "EUR"))
          )
        )
      ),
      ing = BalanceSourceResult(
        ok = true,
        accounts = listOf(
          IngAccountBalance(
            name = "OISTARS Business",
            ibanLast4 = "4321",
            currency = "EUR",
            currentMinor = 428000L,
            availableMinor = 415000L
          )
        )
      )
    )

    composeTestRule.setContent {
      OistarsBillingTheme {
        LiveBalancesCard(
          snapshot = snapshot,
          isLoading = false,
          errorMessage = null,
          isBackendConfigured = true,
          hasBackendKey = true,
          onRefresh = {},
          onConfigureKey = {},
          modifier = Modifier.padding(16.dp)
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/live_balances.png")
  }
}
