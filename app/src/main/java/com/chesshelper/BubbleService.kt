package com.chesshelper

import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

class BubbleService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var bubbleView: View
    private lateinit var bubbleRoot: View
    private lateinit var menuContainer: View
    private lateinit var tvPiece: TextView
    private lateinit var tvSquare: TextView
    private lateinit var btnMenuPause: TextView
    private lateinit var btnMenuColor: TextView
    private lateinit var btnMenuRecalibrate: TextView

    private val serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var analysisJob: Job? = null

    private var stockfish: StockfishEngine? = null
    private var screenCapture: ScreenCaptureManager? = null
    private var calibrator: BoardCalibrator? = null
    private val analyzer = BoardAnalyzer()

    @Volatile private var boardRect: Rect? = null
    @Volatile private var myColorIsWhite = true
    @Volatile private var isCalibrated = false
    @Volatile private var isPaused = false
    private var previousBoard: Array<CharArray>? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        bubbleView = LayoutInflater.from(this).inflate(R.layout.layout_bubble, null)

        bubbleRoot = bubbleView.findViewById(R.id.bubble_root)
        menuContainer = bubbleView.findViewById(R.id.menu_container)
        tvPiece = bubbleView.findViewById(R.id.tv_piece)
        tvSquare = bubbleView.findViewById(R.id.tv_square)
        btnMenuPause = bubbleView.findViewById(R.id.btn_menu_pause)
        btnMenuColor = bubbleView.findViewById(R.id.btn_menu_color)
        btnMenuRecalibrate = bubbleView.findViewById(R.id.btn_menu_recalibrate)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 50
            y = 300
        }

        setupDragListener(params)
        setupMenuActions()
        windowManager.addView(bubbleView, params)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundNotification()

        val resultCode = intent?.getIntExtra("RESULT_CODE", Activity.RESULT_CANCELED)
            ?: return START_NOT_STICKY

        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra("DATA", Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra("DATA")
        }

        myColorIsWhite = intent.getBooleanExtra("IS_WHITE", true)
        updateColorButtonText()

        if (data != null) {
            screenCapture?.stop()
            screenCapture = ScreenCaptureManager(this).apply {
                start(resultCode, data)
            }
            showCalibrator()
        }

        return START_NOT_STICKY
    }

    private fun startForegroundNotification() {
        val channelId = "chess_helper_channel"
        val channel = NotificationChannel(
            channelId,
            "Chess Helper",
            NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Chess Helper faol")
            .setContentText("Shaxmat taxtasi kuzatilmoqda...")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                1,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(1, notification)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupDragListener(params: WindowManager.LayoutParams) {
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var isDragging = false

        bubbleRoot.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 15 || abs(dy) > 15) {
                        isDragging = true
                        params.x = initialX + dx
                        params.y = initialY + dy
                        windowManager.updateViewLayout(bubbleView, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) toggleMenu()
                    true
                }
                else -> false
            }
        }
    }

    private fun toggleMenu() {
        val isVisible = menuContainer.visibility == View.VISIBLE
        menuContainer.visibility = if (isVisible) View.GONE else View.VISIBLE
        updateColorButtonText()
    }

    private fun setupMenuActions() {
        btnMenuPause.setOnClickListener {
            isPaused = !isPaused
            btnMenuPause.text = if (isPaused) "▶ Davom etish" else "⏸ Pauza"
            updateMove(if (isPaused) "⏸" else "●", if (isPaused) "pauza" else "faol")
            menuContainer.visibility = View.GONE
        }

        btnMenuColor.setOnClickListener {
            myColorIsWhite = !myColorIsWhite
            isCalibrated = false
            previousBoard = null
            updateColorButtonText()
            updateMove(if (myColorIsWhite) "♔" else "♚", "tayyor")
            menuContainer.visibility = View.GONE
        }

        btnMenuRecalibrate.setOnClickListener {
            menuContainer.visibility = View.GONE
            showCalibrator()
        }
    }

    private fun showCalibrator() {
        isPaused = true
        isCalibrated = false
        previousBoard = null
        updateMove("⚙", "sozlash")

        calibrator?.hide()
        calibrator = BoardCalibrator(this, windowManager) { rect ->
            boardRect = rect
            isPaused = false
            btnMenuPause.text = "⏸ Pauza"
            updateMove("●", "kuzatuv")
            startAnalysisLoop()
        }.also { it.show() }
    }

    private fun startAnalysisLoop() {
        analysisJob?.cancel()

        if (stockfish == null) {
            stockfish = StockfishEngine(this).apply { start() }
        }

        val moveDetector = MoveDetector { settledBitmap ->
            if (isPaused) return@MoveDetector

            val frameCopy = settledBitmap.copy(Bitmap.Config.ARGB_8888, false)
            serviceScope.launch {
                try {
                    if (!isCalibrated) {
                        analyzer.calibrateFromStartPosition(frameCopy, myColorIsWhite)
                        isCalibrated = true
                        if (!myColorIsWhite) return@launch
                    }

                    val currentBoard = analyzer.recognizeBoard(frameCopy, myColorIsWhite)
                    if (analyzer.didOpponentMove(previousBoard, currentBoard, myColorIsWhite)) {
                        val fen = analyzer.toFen(currentBoard, myColorIsWhite)
                        val bestMove = stockfish?.getBestMove(fen, moveTimeMs = 350)

                        if (bestMove != null && bestMove != "(none)") {
                            val (symbol, square) = analyzer.formatMoveForBubble(currentBoard, bestMove)
                            updateMove(symbol, square)
                        }
                    }
                    previousBoard = currentBoard
                } finally {
                    frameCopy.recycle()
                }
            }
        }

        analysisJob = serviceScope.launch {
            while (isActive) {
                val rect = boardRect
                if (!isPaused && rect != null) {
                    val bmp = screenCapture?.captureBoard(rect)
                    if (bmp != null) {
                        moveDetector.processFrame(bmp)
                        bmp.recycle()
                    }
                }
                delay(450)
            }
        }
    }

    private fun updateColorButtonText() {
        btnMenuColor.text = if (myColorIsWhite) "♔ Rang: Oq" else "♚ Rang: Qora"
    }

    private fun updateMove(pieceSymbol: String, targetSquare: String) {
        tvPiece.post {
            tvPiece.text = pieceSymbol
            tvSquare.text = targetSquare
        }
    }

    override fun onDestroy() {
        analysisJob?.cancel()
        serviceScope.cancel()
        calibrator?.hide()
        stockfish?.stop()
        screenCapture?.stop()
        if (::bubbleView.isInitialized) {
            windowManager.removeView(bubbleView)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
