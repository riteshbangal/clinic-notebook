package com.clinicnotebook.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.clinicnotebook.ui.navigation.ClinicNavHost
import com.clinicnotebook.ui.navigation.TopLevelDestination
import com.clinicnotebook.ui.navigation.navigateToTopLevel

@Composable
fun ClinicNotebookRoot() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = currentDestination?.route?.let { it in TopLevelDestination.routes } == true

    // The outer Scaffold only owns the bottom bar; each screen's own Scaffold handles the
    // status bar, top bar and FAB. Consuming the outer padding stops insets being applied twice.
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                ClinicBottomBar(
                    currentDestination = currentDestination,
                    onNavigate = { route -> navController.navigateToTopLevel(route) },
                )
            }
        },
    ) { innerPadding ->
        ClinicNavHost(
            navController = navController,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        )
    }
}

@Composable
private fun ClinicBottomBar(currentDestination: NavDestination?, onNavigate: (String) -> Unit) {
    NavigationBar {
        TopLevelDestination.entries.forEach { destination ->
            val selected = currentDestination?.hierarchy?.any { it.route == destination.route } == true
            NavigationBarItem(
                selected = selected,
                onClick = { onNavigate(destination.route) },
                icon = { Icon(destination.icon, contentDescription = null) },
                label = { Text(destination.label) },
                modifier = Modifier.testTag("nav_${destination.route}"),
            )
        }
    }
}
