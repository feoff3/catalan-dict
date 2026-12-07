package com.catalandict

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
import com.catalandict.ui.EntryScreen
import com.catalandict.ui.SearchScreen
import com.catalandict.ui.theme.CatalanDictTheme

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
            SearchScreen(onOpen = openEntry)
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
