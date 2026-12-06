package com.example

import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.lumora.camera.CameraViewModel
import com.example.lumora.editor.EditorViewModel
import com.example.lumora.gallery.GalleryViewModel
import com.example.lumora.ui.CameraScreen
import com.example.lumora.ui.CameraSettingsScreen
import com.example.lumora.ui.GalleryScreen
import com.example.lumora.ui.PhotoEditorScreen
import com.example.ui.theme.LumoraTheme

private const val ROUTE_CAMERA = "camera"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_GALLERY = "gallery"
private const val ROUTE_EDITOR = "editor?uri={uri}&meta={meta}"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            LumoraTheme {
                LumoraApp()
            }
        }
    }
}

@Composable
fun LumoraApp() {
    val navController = rememberNavController()
    val cameraViewModel: CameraViewModel = viewModel()

    NavHost(
        navController = navController,
        startDestination = ROUTE_CAMERA
    ) {
        composable(ROUTE_CAMERA) {
            CameraScreen(
                viewModel = cameraViewModel,
                onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                onOpenGallery = { navController.navigate(ROUTE_GALLERY) },
                onOpenEditor = { uriString, metadataLabel ->
                    val encodedUri = Uri.encode(uriString)
                    val encodedMeta = Uri.encode(metadataLabel)
                    navController.navigate("editor?uri=$encodedUri&meta=$encodedMeta")
                }
            )
        }

        composable(ROUTE_SETTINGS) {
            CameraSettingsScreen(
                viewModel = cameraViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(ROUTE_GALLERY) {
            val galleryViewModel: GalleryViewModel = viewModel()
            GalleryScreen(
                viewModel = galleryViewModel,
                onBack = {
                    cameraViewModel.refreshLatestThumbnail()
                    navController.popBackStack()
                },
                onEditPhoto = { uriString, metadataLabel ->
                    val encodedUri = Uri.encode(uriString)
                    val encodedMeta = Uri.encode(metadataLabel)
                    navController.navigate("editor?uri=$encodedUri&meta=$encodedMeta")
                }
            )
        }

        composable(
            route = ROUTE_EDITOR,
            arguments = listOf(
                navArgument("uri") { type = NavType.StringType },
                navArgument("meta") {
                    type = NavType.StringType
                    defaultValue = ""
                }
            )
        ) { backStackEntry ->
            val rawUri = backStackEntry.arguments?.getString("uri").orEmpty()
            val rawMeta = backStackEntry.arguments?.getString("meta").orEmpty()
            val decodedUri = Uri.decode(rawUri)
            val decodedMeta = Uri.decode(rawMeta)
            val editorViewModel: EditorViewModel = viewModel()

            PhotoEditorScreen(
                viewModel = editorViewModel,
                uriString = decodedUri,
                metadataLabel = decodedMeta,
                onBack = {
                    cameraViewModel.refreshLatestThumbnail()
                    navController.popBackStack()
                },
                onSaved = {
                    cameraViewModel.refreshLatestThumbnail()
                },
                onDeleted = {
                    cameraViewModel.refreshLatestThumbnail()
                    navController.popBackStack()
                }
            )
        }
    }
}
