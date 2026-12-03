package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.SyncConflictDialog
import com.example.ui.screens.AdminManageScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.LearningScreen
import com.example.ui.theme.EduSyncTheme
import com.example.ui.viewmodel.EduSyncViewModel
import kotlinx.serialization.Serializable

@Serializable data object DashboardRoute

@Serializable data object LearningRoute

@Serializable data object ManageRoute

private data class NavItem(
  val route: Any,
  val label: String,
  val icon: ImageVector,
  val testTag: String,
)

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val app = application as EduSyncApplication
    setContent {
      EduSyncTheme {
        val viewModel: EduSyncViewModel =
          viewModel(factory = EduSyncViewModel.Factory(app.repository))
        EduSyncAppRoot(viewModel = viewModel)
      }
    }
  }
}

@Composable
fun EduSyncAppRoot(viewModel: EduSyncViewModel) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  var showConflictDialog by remember { mutableStateOf(false) }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    viewModel.onAppResumed()
  }

  if (!uiState.isAuthenticated) {
    Scaffold(
      contentWindowInsets = WindowInsets.safeDrawing,
      modifier = Modifier.fillMaxSize(),
    ) { innerPadding ->
      AuthScreen(
        uiState = uiState,
        onSignIn = viewModel::signIn,
        onSignUp = viewModel::signUp,
        onTestConnection = viewModel::testConnection,
        onTabChanged = viewModel::clearAuthMessages,
        modifier = Modifier.padding(innerPadding),
      )
    }
    return
  }

  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = navBackStackEntry?.destination

  val navItems =
    listOf(
      NavItem(DashboardRoute, "Beranda", Icons.Rounded.Home, "nav_dashboard"),
      NavItem(LearningRoute, "Akademik", Icons.AutoMirrored.Rounded.MenuBook, "nav_learning"),
      NavItem(ManageRoute, "Kelola", Icons.Rounded.AdminPanelSettings, "nav_manage"),
    )

  fun navigateTo(route: Any) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 600.dp

    Scaffold(
      contentWindowInsets = WindowInsets.safeDrawing,
      bottomBar = {
        if (!useRail) {
          NavigationBar(windowInsets = WindowInsets.navigationBars) {
            navItems.forEach { item ->
              val selected =
                when (item.route) {
                  is DashboardRoute -> currentDestination?.hasRoute<DashboardRoute>() == true
                  is LearningRoute -> currentDestination?.hasRoute<LearningRoute>() == true
                  is ManageRoute -> currentDestination?.hasRoute<ManageRoute>() == true
                  else -> false
                }
              NavigationBarItem(
                selected = selected,
                onClick = { navigateTo(item.route) },
                icon = {
                  if (item.route is ManageRoute && uiState.pendingCount > 0) {
                    BadgedBox(badge = { Badge { Text("${uiState.pendingCount}") } }) {
                      Icon(item.icon, contentDescription = item.label)
                    }
                  } else {
                    Icon(item.icon, contentDescription = item.label)
                  }
                },
                label = { Text(item.label) },
                modifier = Modifier.testTag(item.testTag),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useRail) {
          NavigationRail {
            navItems.forEach { item ->
              val selected =
                when (item.route) {
                  is DashboardRoute -> currentDestination?.hasRoute<DashboardRoute>() == true
                  is LearningRoute -> currentDestination?.hasRoute<LearningRoute>() == true
                  is ManageRoute -> currentDestination?.hasRoute<ManageRoute>() == true
                  else -> false
                }
              NavigationRailItem(
                selected = selected,
                onClick = { navigateTo(item.route) },
                icon = { Icon(item.icon, contentDescription = item.label) },
                label = { Text(item.label) },
                modifier = Modifier.testTag(item.testTag),
              )
            }
          }
        }

        NavHost(
          navController = navController,
          startDestination = DashboardRoute,
          modifier = Modifier.weight(1f).fillMaxSize(),
        ) {
          composable<DashboardRoute> {
            DashboardScreen(
              uiState = uiState,
              onSyncNow = viewModel::syncNow,
              onTestConnection = viewModel::testConnection,
              onOpenConflicts = { showConflictDialog = true },
              onSignOut = viewModel::signOut,
              onNavigateToLearning = { navigateTo(LearningRoute) },
              onNavigateToManage = { navigateTo(ManageRoute) },
            )
          }
          composable<LearningRoute> {
            LearningScreen(
              uiState = uiState,
              onSyncNow = viewModel::syncNow,
              onOpenConflicts = { showConflictDialog = true },
              onSaveMaterial = { id, schoolId, classId, title, subject, desc, body, ver ->
                viewModel.saveMaterial(id, schoolId, classId, title, subject, desc, body, null, ver)
              },
              onSaveAssignment = viewModel::saveAssignment,
              onSubmitAssignment = viewModel::submitAssignment,
              onGradeSubmission = viewModel::gradeSubmission,
              onUploadDocument = viewModel::uploadDocument,
              onDeleteRecord = viewModel::deleteRecord,
            )
          }
          composable<ManageRoute> {
            AdminManageScreen(
              uiState = uiState,
              onSyncNow = viewModel::syncNow,
              onOpenConflicts = { showConflictDialog = true },
              onSaveSchool = viewModel::saveSchool,
              onSaveClass = viewModel::saveClass,
              onUpdateUserRole = viewModel::updateUserRole,
              onDeleteRecord = viewModel::deleteRecord,
            )
          }
        }
      }
    }
  }

  if (showConflictDialog && uiState.conflicts.isNotEmpty()) {
    SyncConflictDialog(
      conflicts = uiState.conflicts,
      onKeepServer = { conflict ->
        viewModel.resolveConflictKeepServer(conflict)
        if (uiState.conflicts.size <= 1) showConflictDialog = false
      },
      onKeepLocal = { conflict ->
        viewModel.resolveConflictKeepLocal(conflict)
        if (uiState.conflicts.size <= 1) showConflictDialog = false
      },
      onDismiss = { showConflictDialog = false },
    )
  }
}
