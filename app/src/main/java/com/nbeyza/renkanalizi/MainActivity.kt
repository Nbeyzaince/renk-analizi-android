package com.nbeyza.renkanalizi

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.nbeyza.renkanalizi.ui.theme.RenkAnaliziTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RenkAnaliziTheme {
                KameraEkrani(aktivite = this@MainActivity)
            }
        }
    }
}

// İzin kontrolü: izin varsa kamerayı göster, yoksa iste
@Composable
fun KameraEkrani(aktivite: ComponentActivity) {
    var izinVar by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(aktivite, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }

    val izinIsteyici = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { verildi -> izinVar = verildi }

    // Uygulama açılınca izin yoksa hemen sor
    LaunchedEffect(Unit) {
        if (!izinVar) izinIsteyici.launch(Manifest.permission.CAMERA)
    }

    if (izinVar) {
        KameraOnizleme(aktivite)
    } else {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("Renk analizi için kamera izni gerekiyor.")
                Spacer(Modifier.height(16.dp))
                Button(onClick = { izinIsteyici.launch(Manifest.permission.CAMERA) }) {
                    Text("İzin ver")
                }
            }
        }
    }
}

// Ön kameranın canlı görüntüsünü tam ekran gösterir
@Composable
fun KameraOnizleme(aktivite: ComponentActivity) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            val onizlemeView = PreviewView(context)
            val saglayiciFuture = ProcessCameraProvider.getInstance(context)

            saglayiciFuture.addListener({
                val saglayici = saglayiciFuture.get()
                val onizleme = Preview.Builder().build()
                onizleme.setSurfaceProvider(onizlemeView.surfaceProvider)

                saglayici.unbindAll()
                saglayici.bindToLifecycle(
                    aktivite,
                    CameraSelector.DEFAULT_FRONT_CAMERA,   // ten analizi için ön kamera
                    onizleme
                )
            }, ContextCompat.getMainExecutor(context))

            onizlemeView
        }
    )
}