package com.example.inventoryscanner

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.inventoryscanner.data.InventoryDbHelper
import com.example.inventoryscanner.data.InventoryRecord
import com.example.inventoryscanner.scanner.BarcodeAnalyzer
import com.example.inventoryscanner.scanner.BarcodeClassifier
import com.example.inventoryscanner.scanner.BarcodeScanType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {

    private lateinit var db: InventoryDbHelper
    private lateinit var cameraExecutor: ExecutorService
    private lateinit var previewView: PreviewView
    private lateinit var statusText: TextView
    private lateinit var currentRoomText: TextView
    private lateinit var duplicatePanel: LinearLayout
    private lateinit var duplicateText: TextView
    private lateinit var recordsContainer: LinearLayout

    private var currentRoomCode: String? = null
    private var pendingDuplicate: PendingDuplicate? = null
    private var handlingObjectScan = false

    private val requestCameraPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            setStatus("Permiso concedido. Escanea primero una sala.")
            startCamera()
        } else {
            setStatus("Sin permiso de cámara no se pueden leer códigos de barras.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = InventoryDbHelper(applicationContext)
        cameraExecutor = Executors.newSingleThreadExecutor()
        buildUi()
        loadRecords()
        ensureCameraPermission()
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
        db.close()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
        }

        previewView = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1.0f
            )
        }
        root.addView(previewView)

        val scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1.15f
            )
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp, 14.dp, 16.dp, 18.dp)
        }
        scrollView.addView(panel)

        val title = TextView(this).apply {
            text = "Gestión de inventario"
            textSize = 22f
            setTextColor(Color.BLACK)
            setPadding(0, 0, 0, 8.dp)
        }
        panel.addView(title)

        currentRoomText = TextView(this).apply {
            text = "Sala activa: ninguna"
            textSize = 17f
            setTextColor(Color.rgb(30, 30, 30))
            setPadding(0, 0, 0, 6.dp)
        }
        panel.addView(currentRoomText)

        statusText = TextView(this).apply {
            text = "Inicializando cámara..."
            textSize = 15f
            setTextColor(Color.rgb(65, 65, 65))
            setPadding(0, 0, 0, 10.dp)
        }
        panel.addView(statusText)

        duplicatePanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(12.dp, 12.dp, 12.dp, 12.dp)
            setBackgroundColor(Color.rgb(245, 245, 245))
        }
        duplicateText = TextView(this).apply {
            textSize = 15f
            setTextColor(Color.BLACK)
            setPadding(0, 0, 0, 8.dp)
        }
        duplicatePanel.addView(duplicateText)

        val duplicateActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        duplicateActions.addView(Button(this).apply {
            text = "Actualizar ubicación"
            isAllCaps = false
            setOnClickListener { updatePendingDuplicate() }
        })
        duplicateActions.addView(Button(this).apply {
            text = "Ignorar"
            isAllCaps = false
            setOnClickListener {
                pendingDuplicate = null
                duplicatePanel.visibility = View.GONE
                setStatus("Duplicado ignorado.")
            }
        })
        duplicatePanel.addView(duplicateActions)
        panel.addView(duplicatePanel)

        val helper = TextView(this).apply {
            text = "Formato esperado: SALA:<id> para salas. OBJ:<id>, ITEM:<id>, ASSET:<id> o EAN/UPC numérico para objetos."
            textSize = 13f
            setTextColor(Color.rgb(90, 90, 90))
            setPadding(0, 10.dp, 0, 12.dp)
        }
        panel.addView(helper)

        panel.addView(Button(this).apply {
            text = "Borrar tabla local"
            isAllCaps = false
            setOnClickListener { clearInventory() }
        })

        val tableTitle = TextView(this).apply {
            text = "Tabla local"
            textSize = 18f
            setTextColor(Color.BLACK)
            setPadding(0, 16.dp, 0, 8.dp)
        }
        panel.addView(tableTitle)

        recordsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        panel.addView(recordsContainer)

        root.addView(scrollView)
        setContentView(root)
    }

    private fun ensureCameraPermission() {
        when (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)) {
            PackageManager.PERMISSION_GRANTED -> startCamera()
            else -> requestCameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            val imageAnalysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { analysis ->
                    analysis.setAnalyzer(cameraExecutor, BarcodeAnalyzer { rawValue ->
                        runOnUiThread { handleBarcode(rawValue) }
                    })
                }

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageAnalysis
                )
                setStatus("Cámara lista. Escanea primero un código de sala.")
            } catch (exception: Exception) {
                setStatus("No se pudo iniciar la cámara: ${exception.message ?: "error desconocido"}")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun handleBarcode(rawValue: String) {
        when (val scanType = BarcodeClassifier.classify(rawValue)) {
            is BarcodeScanType.Room -> {
                currentRoomCode = scanType.code
                currentRoomText.text = "Sala activa: ${scanType.code}"
                duplicatePanel.visibility = View.GONE
                pendingDuplicate = null
                setStatus("Sala seleccionada. Ahora escanea objetos para vincularlos con esta sala.")
            }

            is BarcodeScanType.ObjectCode -> handleObject(scanType.code)

            is BarcodeScanType.Invalid -> setStatus(scanType.reason)
        }
    }

    private fun handleObject(objectCode: String) {
        val roomCode = currentRoomCode
        if (roomCode == null) {
            setStatus("Escanea primero un código de sala antes de registrar objetos.")
            return
        }
        if (handlingObjectScan) return

        handlingObjectScan = true
        lifecycleScope.launch {
            try {
                val existing = withContext(Dispatchers.IO) { db.findByObjectCode(objectCode) }
                if (existing == null) {
                    val now = System.currentTimeMillis()
                    withContext(Dispatchers.IO) {
                        db.insert(
                            InventoryRecord(
                                id = 0,
                                objectCode = objectCode,
                                roomCode = roomCode,
                                scannedAtMillis = now
                            )
                        )
                    }
                    duplicatePanel.visibility = View.GONE
                    pendingDuplicate = null
                    setStatus("Objeto registrado y vinculado con $roomCode.")
                    loadRecords()
                } else {
                    pendingDuplicate = PendingDuplicate(existing = existing, targetRoomCode = roomCode)
                    duplicateText.text = "El objeto $objectCode ya estaba en la tabla. Sala registrada: ${existing.roomCode}. Último timestamp: ${existing.formattedTimestamp()}."
                    duplicatePanel.visibility = View.VISIBLE
                    setStatus("Código duplicado detectado. Puedes actualizar su ubicación o ignorarlo.")
                }
            } finally {
                handlingObjectScan = false
            }
        }
    }

    private fun updatePendingDuplicate() {
        val duplicate = pendingDuplicate ?: return
        lifecycleScope.launch {
            val now = System.currentTimeMillis()
            withContext(Dispatchers.IO) {
                db.updateObjectLocation(
                    objectCode = duplicate.existing.objectCode,
                    roomCode = duplicate.targetRoomCode,
                    scannedAtMillis = now
                )
            }
            duplicatePanel.visibility = View.GONE
            pendingDuplicate = null
            setStatus("Objeto actualizado con nueva sala y timestamp.")
            loadRecords()
        }
    }

    private fun loadRecords() {
        lifecycleScope.launch {
            val records = withContext(Dispatchers.IO) { db.listAll() }
            renderRecords(records)
        }
    }

    private fun renderRecords(records: List<InventoryRecord>) {
        recordsContainer.removeAllViews()
        if (records.isEmpty()) {
            recordsContainer.addView(TextView(this).apply {
                text = "Sin registros todavía."
                textSize = 14f
                setTextColor(Color.rgb(100, 100, 100))
            })
            return
        }

        records.forEach { record ->
            val row = TextView(this).apply {
                text = "Objeto: ${record.objectCode}\nSala: ${record.roomCode}\nTimestamp: ${record.formattedTimestamp()}"
                textSize = 14f
                setTextColor(Color.BLACK)
                setPadding(10.dp, 10.dp, 10.dp, 10.dp)
                setBackgroundColor(Color.rgb(250, 250, 250))
            }
            recordsContainer.addView(row)
            recordsContainer.addView(View(this).apply {
                setBackgroundColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    8.dp
                )
            })
        }
    }

    private fun clearInventory() {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { db.deleteAll() }
            pendingDuplicate = null
            duplicatePanel.visibility = View.GONE
            setStatus("Tabla local borrada.")
            loadRecords()
        }
    }

    private fun setStatus(message: String) {
        statusText.text = message
    }

    private val Int.dp: Int
        get() = (this * resources.displayMetrics.density).toInt()

    private data class PendingDuplicate(
        val existing: InventoryRecord,
        val targetRoomCode: String
    )
}
