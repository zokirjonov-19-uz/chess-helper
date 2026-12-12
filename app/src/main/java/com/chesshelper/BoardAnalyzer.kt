package com.chesshelper

import android.graphics.Bitmap
import kotlin.math.abs

class BoardAnalyzer {
    private val templates = mutableMapOf<Char, IntArray>()
    private val cellSize = 24

    fun calibrateFromStartPosition(boardBitmap: Bitmap, playingAsWhite: Boolean) {
        templates.clear()
        val startLayout = arrayOf(
            "rnbqkbnr",
            "pppppppp",
            "........",
            "........",
            "........",
            "........",
            "PPPPPPPP",
            "RNBQKBNR"
        )

        val sqW = boardBitmap.width / 8
        val sqH = boardBitmap.height / 8

        for (row in 0 until 8) {
            for (col in 0 until 8) {
                val fenRow = if (playingAsWhite) row else 7 - row
                val fenCol = if (playingAsWhite) col else 7 - col
                val piece = startLayout[fenRow][fenCol]

                if (piece != '.' && !templates.containsKey(piece)) {
                    val cellBmp = Bitmap.createBitmap(boardBitmap, col * sqW, row * sqH, sqW, sqH)
                    templates[piece] = extractPieceSignature(cellBmp)
                    cellBmp.recycle()
                }
            }
        }
    }

    fun recognizeBoard(boardBitmap: Bitmap, playingAsWhite: Boolean): Array<CharArray> {
        val board = Array(8) { CharArray(8) { '.' } }
        val sqW = boardBitmap.width / 8
        val sqH = boardBitmap.height / 8

        for (row in 0 until 8) {
            for (col in 0 until 8) {
                val cellBmp = Bitmap.createBitmap(boardBitmap, col * sqW, row * sqH, sqW, sqH)
                val piece = matchSquare(cellBmp)
                cellBmp.recycle()

                val fenRow = if (playingAsWhite) row else 7 - row
                val fenCol = if (playingAsWhite) col else 7 - col
                board[fenRow][fenCol] = piece
            }
        }
        return board
    }

    private fun extractPieceSignature(cellBmp: Bitmap): IntArray {
        val scaled = Bitmap.createScaledBitmap(cellBmp, cellSize, cellSize, true)
        val pixels = IntArray(cellSize * cellSize)
        scaled.getPixels(pixels, 0, cellSize, 0, 0, cellSize, cellSize)
        scaled.recycle()

        val bg = pixels[cellSize + 1]
        val bgR = (bg shr 16) and 0xFF
        val bgG = (bg shr 8) and 0xFF
        val bgB = bg and 0xFF

        val signature = IntArray(cellSize * cellSize)
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF

            val colorDist = abs(r - bgR) + abs(g - bgG) + abs(b - bgB)
            if (colorDist < 45) {
                signature[i] = 0
            } else {
                val luma = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
                signature[i] = luma.coerceIn(1, 255)
            }
        }
        return signature
    }

    private fun matchSquare(cellBmp: Bitmap): Char {
        val sig = extractPieceSignature(cellBmp)
        val fgCount = sig.count { it > 0 }
        if (fgCount < (cellSize * cellSize * 0.07)) return '.'

        var bestPiece = '.'
        var bestScore = Long.MAX_VALUE

        for ((piece, tmpl) in templates) {
            var diff = 0L
            for (i in sig.indices) {
                diff += abs(sig[i] - tmpl[i])
            }
            if (diff < bestScore) {
                bestScore = diff
                bestPiece = piece
            }
        }
        return bestPiece
    }

    fun toFen(board: Array<CharArray>, myColorIsWhite: Boolean): String {
        val sb = StringBuilder()
        for (r in 0 until 8) {
            var emptyCount = 0
            for (c in 0 until 8) {
                val ch = board[r][c]
                if (ch == '.') {
                    emptyCount++
                } else {
                    if (emptyCount > 0) {
                        sb.append(emptyCount)
                        emptyCount = 0
                    }
                    sb.append(ch)
                }
            }
            if (emptyCount > 0) sb.append(emptyCount)
            if (r < 7) sb.append('/')
        }
        val turn = if (myColorIsWhite) "w" else "b"
        sb.append(" $turn KQkq - 0 1")
        return sb.toString()
    }

    fun formatMoveForBubble(board: Array<CharArray>, uciMove: String): Pair<String, String> {
        if (uciMove.length < 4) return Pair("?", uciMove)

        val fromCol = uciMove[0] - 'a'
        val fromRow = 8 - (uciMove[1] - '0')
        val targetSquare = uciMove.substring(2, 4)

        val pieceChar = board.getOrNull(fromRow)?.getOrNull(fromCol) ?: '.'
        val symbol = when (pieceChar.lowercaseChar()) {
            'k' -> "♚"
            'q' -> "♛"
            'r' -> "♜"
            'b' -> "♝"
            'n' -> "♞"
            'p' -> "♟"
            else -> "●"
        }
        return Pair(symbol, targetSquare)
    }

    fun didOpponentMove(
        prev: Array<CharArray>?,
        curr: Array<CharArray>,
        myColorIsWhite: Boolean
    ): Boolean {
        if (prev == null) return true
        for (r in 0 until 8) {
            for (c in 0 until 8) {
                if (prev[r][c] != curr[r][c]) {
                    val movedPiece = if (curr[r][c] != '.') curr[r][c] else prev[r][c]
                    val isPieceWhite = movedPiece.isUpperCase()
                    if (isPieceWhite != myColorIsWhite) return true
                }
            }
        }
        return false
    }
}
