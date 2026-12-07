package com.feoffapp.catalandict

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.feoffapp.catalandict.ui.DrillScreen
import com.feoffapp.catalandict.ui.DrillSetupScreen
import com.feoffapp.catalandict.ui.EntryScreen
import com.feoffapp.catalandict.ui.SearchScreen
import com.feoffapp.catalandict.ui.theme.CatalanDictTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CatalanDictTheme { AppNavigation() }
        }
    }
}

@Composable
private fun AppNavigation() {
    val nav = rememberNavController()
    val openEntry: (Long, String?) -> Unit = { id, highlight ->
        val hl = highlight?.let { "?hl=" + Uri.encode(it) } ?: ""
        nav.navigate("entry/$id$hl")
    }
    NavHost(navController = nav, startDestination = "search") {
        composable("search") {
            SearchScreen(onOpen = openEntry, onDrill = { nav.navigate("drill") })
        }
        composable("drill") {
            DrillSetupScreen(
                onBack = { nav.popBackStack() },
                onStart = { tenses, commonOnly ->
                    nav.navigate("drill/run?tenses=${Uri.encode(tenses.joinToString("|"))}&common=$commonOnly")
                },
            )
        }
        composable(
            "drill/run?tenses={tenses}&common={common}",
            arguments = listOf(
                navArgument("tenses") { type = NavType.StringType; defaultValue = "" },
                navArgument("common") { type = NavType.BoolType; defaultValue = true },
            ),
        ) { backStack ->
            val tenses = backStack.arguments?.getString("tenses").orEmpty().split('|').filter { it.isNotBlank() }
            DrillScreen(
                tenseKeys = tenses,
                commonOnly = backStack.arguments?.getBoolean("common") ?: true,
                // "End drill" goes straight back to the dictionary
                onEnd = { nav.popBackStack("search", inclusive = false) },
            )
        }
        composable(
            "entry/{id}?hl={hl}",
            arguments = listOf(
                navArgument("id") { type = NavType.LongType },
                navArgument("hl") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { backStack ->
            EntryScreen(
                entryId = backStack.arguments?.getLong("id") ?: 0L,
                highlightForm = backStack.arguments?.getString("hl"),
                onBack = { nav.popBackStack() },
                onOpen = openEntry,
            )
        }
    }
}
