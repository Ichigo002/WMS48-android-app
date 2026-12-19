package com.example.wms48_app

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.wms48_app.ble.BleConnectionState
import com.example.wms48_app.ble.BleManager
import com.example.wms48_app.ble.BleProtocol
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

    val context = LocalContext.current
    val connectionState by BleManager.connectionState.collectAsState()
    val isScanning by BleManager.isScanning.collectAsState()
    val connectedDevice by BleManager.connectedDevice.collectAsState()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        if (permissions.values.all { it }) {
            BleManager.startScan(filterByServiceUuid = true, autoConnectFirst = true)
        }
    }

    val (statusEmoji, statusText, statusColors) = when {
        connectionState == BleConnectionState.CONNECTED -> Triple(
            "🟢",
            stringResource(
                R.string.ble_status_connected,
                connectedDevice?.name ?: connectedDevice?.address ?: "WMS",
            ),
            ButtonDefaults.buttonColors(
                containerColor = Color(0xFF2E7D32),
                contentColor = Color.White,
            ),
        )
        connectionState == BleConnectionState.CONNECTING -> Triple(
            "🟡",
            stringResource(R.string.ble_status_connecting),
            ButtonDefaults.buttonColors(
                containerColor = Color(0xFFE65100),
                contentColor = Color.White,
            ),
        )
        connectionState == BleConnectionState.DISCONNECTING -> Triple(
            "🟠",
            stringResource(R.string.ble_status_disconnecting),
            ButtonDefaults.buttonColors(
                containerColor = Color(0xFFD84315),
                contentColor = Color.White,
            ),
        )
        isScanning -> Triple(
            "🔵",
            stringResource(R.string.ble_status_scanning),
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        )
        else -> Triple(
            "🔴",
            stringResource(R.string.ble_status_disconnected),
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
            ),
        )
    }

    val screenTitle = when {
        currentRoute == Screen.MainScreen.route -> stringResource(R.string.nav_main_screen)
        currentRoute == Screen.TextScreen.route -> stringResource(R.string.nav_text_screen)
        currentRoute?.startsWith(Screen.DetailScreen.route) == true -> stringResource(R.string.nav_detail_screen)
        currentRoute == Screen.BLETestScreen.route -> stringResource(R.string.nav_ble_test)
        currentRoute == Screen.SettingsScreen.route -> stringResource(R.string.nav_settings)
        else -> stringResource(R.string.app_name)
    }

    val menuItems = listOf(
        DrawerMenuItem(
            label = stringResource(R.string.nav_main_screen),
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
            label = stringResource(R.string.nav_text_screen),
            selected = currentRoute == Screen.TextScreen.route,
            onClick = {
                scope.launch { drawerState.close() }
                navController.navigate(Screen.TextScreen.route) {
                    launchSingleTop = true
                }
                if(connectionState == BleConnectionState.CONNECTED)
                {
                    BleManager.writeUInt8(BleProtocol.SCENE_INDEX_CHAR, 0x01)
                }
                else
                {
                    Toast.makeText(context, R.string.ble_error_not_connected, Toast.LENGTH_SHORT).show()
                }
            },
        ),
        DrawerMenuItem(
            label = stringResource(R.string.nav_detail_screen),
            selected = currentRoute?.startsWith(Screen.DetailScreen.route) == true,
            onClick = {
                scope.launch { drawerState.close() }
                navController.navigate(Screen.DetailScreen.withArgs("Natalia")) {
                    launchSingleTop = true
                }
            },
        ),
        DrawerMenuItem(
            label = stringResource(R.string.nav_ble_test),
            selected = currentRoute == Screen.BLETestScreen.route,
            onClick = {
                scope.launch { drawerState.close() }
                navController.navigate(Screen.BLETestScreen.route) {
                    launchSingleTop = true
                }
            },
        ),
        DrawerMenuItem(
            label = stringResource(R.string.nav_settings),
            selected = currentRoute == Screen.SettingsScreen.route,
            onClick = {
                scope.launch { drawerState.close() }
                navController.navigate(Screen.SettingsScreen.route) {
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
                    text = stringResource(R.string.menu_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 28.dp, end = 28.dp, top = 16.dp, bottom = 8.dp),
                )
                Button(
                    onClick = {
                        when {
                            (connectionState == BleConnectionState.CONNECTED) ||
                                (connectionState == BleConnectionState.CONNECTING) -> {
                                BleManager.disconnect()
                            }
                            isScanning -> {
                                BleManager.stopScan()
                            }
                            BleManager.hasPermissions(context) -> {
                                BleManager.startScan(
                                    filterByServiceUuid = true,
                                    autoConnectFirst = true,
                                )
                            }
                            else -> {
                                permissionLauncher.launch(BleManager.requiredPermissions())
                            }
                        }
                    },
                    colors = statusColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = statusEmoji)
                        Spacer(Modifier.width(8.dp))
                        Text(text = statusText)
                    }
                }
                Spacer(Modifier.height(8.dp))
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
                                contentDescription = stringResource(R.string.open_menu),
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
                    MainScreen()
                }
                composable(route = Screen.TextScreen.route) {
                    TextScreen()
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
                composable(route = Screen.SettingsScreen.route) {
                    SettingsScreen()
                }
            }
        }
    }
}
