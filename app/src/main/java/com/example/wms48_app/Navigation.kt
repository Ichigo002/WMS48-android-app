package com.example.wms48_app

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch

private data class DrawerMenuItem(
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit,
)

@Composable
fun Navigation(modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val screenTitle = when {
        currentRoute == Screen.MainScreen.route -> "Main Screen"
        currentRoute?.startsWith(Screen.DetailScreen.route) == true -> "Detail Screen"
        currentRoute == Screen.BLETestScreen.route -> "BLETest"
        else -> "WMS48"
    }

    val menuItems = listOf(
        DrawerMenuItem(
            label = "Main Screen",
            selected = currentRoute == Screen.MainScreen.route,
            onClick = {
                scope.launch { drawerState.close() }
                navController.navigate(Screen.MainScreen.route) {
                    popUpTo(Screen.MainScreen.route) {
                        inclusive = false
                    }
                    launchSingleTop = true
                }
            },
        ),
        DrawerMenuItem(
            label = "Detail Screen",
            selected = currentRoute?.startsWith(Screen.DetailScreen.route) == true,
            onClick = {
                scope.launch { drawerState.close() }
                navController.navigate(Screen.DetailScreen.withArgs("Natalia")) {
                    launchSingleTop = true
                }
            },
        ),
        DrawerMenuItem(
            label = "BLETest",
            selected = currentRoute == Screen.BLETestScreen.route,
            onClick = {
                scope.launch { drawerState.close() }
                navController.navigate(Screen.BLETestScreen.route) {
                    launchSingleTop = true
                }
            },
        ),
    )

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        modifier = modifier,
        drawerContent = {
            ModalDrawerSheet {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Menu",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 16.dp),
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                Spacer(Modifier.height(8.dp))
                menuItems.forEach { item ->
                    NavigationDrawerItem(
                        label = { Text(item.label) },
                        selected = item.selected,
                        onClick = item.onClick,
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )
                }
            }
        },
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    title = { Text(text = screenTitle) },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_menu),
                                contentDescription = "Open menu",
                            )
                        }
                    },
                )
            },
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = Screen.MainScreen.route,
                modifier = Modifier.padding(innerPadding),
            ) {
                composable(route = Screen.MainScreen.route) {
                    MainScreen(navController = navController)
                }
                composable(
                    route = Screen.DetailScreen.route + "/{name}", // /{name}/{age}/...
                    arguments = listOf(
                        navArgument("name") {
                            type = NavType.StringType
                            defaultValue = "Natalia"
                            nullable = true
                        },
                    ),
                ) { entry ->
                    DetailScreen(name = entry.arguments?.getString("name"))
                }
                composable(route = Screen.BLETestScreen.route) {
                    BLETestScreen()
                }
            }
        }
    }
}
