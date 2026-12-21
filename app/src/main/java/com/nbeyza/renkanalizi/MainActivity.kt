package com.nbeyza.renkanalizi

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.nbeyza.renkanalizi.ui.theme.RenkAnaliziTheme

// Uygulamanın renkleri (sulu boya kartelası temasıyla uyumlu)
val Krem = Color(0xFFF6F1E7)
val Kiremit = Color(0xFFC1693C)
val KoyuKahve = Color(0xFF3B2F25)
val SoluKahve = Color(0xFF8A7B66)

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

// İzin kontrolü: izin varsa ana ekranı göster, yoksa iste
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

    LaunchedEffect(Unit) {
        if (!izinVar) izinIsteyici.launch(Manifest.permission.CAMERA)
    }

    if (izinVar) {
        AnaEkran(aktivite)
    } else {
        Box(
            Modifier.fillMaxSize().background(Krem).padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Renk Analizi",
                    fontSize = 28.sp,
                    fontFamily = FontFamily.Serif,
                    color = KoyuKahve
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Ten rengini analiz edebilmemiz için kamera iznine ihtiyacımız var.",
                    color = SoluKahve,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = { izinIsteyici.launch(Manifest.permission.CAMERA) },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Kiremit)
                ) {
                    Text("Kameraya izin ver")
                }
            }
        }
    }
}

// Ana ekran: başlık, kamera görüntüsü ve alttaki bilgi kartı
@Composable
fun AnaEkran(aktivite: ComponentActivity) {
    val context = LocalContext.current
    var onKamera by remember { mutableStateOf(true) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Krem)
            .systemBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Başlık
        Text(
            "Renk Analizi",
            fontSize = 28.sp,
            fontFamily = FontFamily.Serif,
            color = KoyuKahve
        )
        Text(
            "Sana en çok yakışan renkleri keşfet",
            fontSize = 14.sp,
            color = SoluKahve
        )

        Spacer(Modifier.height(12.dp))

        // Kamera görüntüsü (köşeleri yuvarlatılmış)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color.Black)
        ) {
            KameraOnizleme(aktivite, onKamera, Modifier.fillMaxSize())

            // Sol üst: hangi kamera açık
            Surface(
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
                shape = RoundedCornerShape(12.dp),
                color = Color.Black.copy(alpha = 0.5f)
            ) {
                Text(
                    if (onKamera) "Ön kamera" else "Arka kamera",
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            // Sağ üst: kamerayı çevir butonu
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onKamera = !onKamera },
                shape = RoundedCornerShape(12.dp),
                color = Color.White.copy(alpha = 0.85f)
            ) {
                Text(
                    "↻  Çevir",
                    color = KoyuKahve,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Alt bilgi kartı
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = Color.White
        ) {
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "Ölçüme hazır mısın?",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KoyuKahve
                )
                Text(
                    "Gün ışığında ve makyajsız ol. Beyaz bir kâğıdı çenenin altına tut.",
                    fontSize = 13.sp,
                    color = SoluKahve
                )
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = {
                        Toast.makeText(context, "Ölçüm özelliği bir sonraki sürümde geliyor", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Kiremit)
                ) {
                    Text("Ölçümü başlat", fontSize = 16.sp)
                }
            }
        }
    }
}

// Kamera görüntüsü: onKamera değiştikçe ön/arka kamera arasında geçiş yapar
@Composable
fun KameraOnizleme(aktivite: ComponentActivity, onKamera: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val onizlemeView = remember { PreviewView(context) }

    LaunchedEffect(onKamera) {
        val saglayiciFuture = ProcessCameraProvider.getInstance(context)
        saglayiciFuture.addListener({
            val saglayici = saglayiciFuture.get()
            val onizleme = Preview.Builder().build()
            onizleme.setSurfaceProvider(onizlemeView.surfaceProvider)

            val secici = if (onKamera) CameraSelector.DEFAULT_FRONT_CAMERA
            else CameraSelector.DEFAULT_BACK_CAMERA

            saglayici.unbindAll()
            saglayici.bindToLifecycle(aktivite, secici, onizleme)
        }, ContextCompat.getMainExecutor(context))
    }

    AndroidView(factory = { onizlemeView }, modifier = modifier)
}