private var isDraggingPointer = false
    private var pointerTouchOffsetX = 0f
    private var pointerTouchOffsetY = 0f

    private fun setupTouchInteractions() {
        scaleDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                scaleFactor = (scaleFactor * detector.scaleFactor).coerceIn(0.8f, 4.0f)
                applyZoomAndRotation()
                return true
            }
        })

        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                if (!isDraggingPointer) {
                    toggleBarsAndStatusBar()
                    return true
                }
                return false
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                scaleFactor = if (scaleFactor > 1.1f) 1.0f else 2.0f
                applyZoomAndRotation()
                return true
            }
        })

        binding.rvPdfPages.addOnItemTouchListener(object : RecyclerView.OnItemTouchListener {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                if (e.pointerCount >= 2) {
                    isDraggingPointer = false
                    scaleDetector.onTouchEvent(e)
                    return true
                }

                if (isPointerEnabled) {
                    when (e.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            if (isTouchOnHandPointer(e.x, e.y)) {
                                isDraggingPointer = true
                                pointerTouchOffsetX = e.x - binding.ivVirtualPointer.translationX
                                pointerTouchOffsetY = e.y - binding.ivVirtualPointer.translationY
                                return true
                            }
                            isDraggingPointer = false
                        }
                        MotionEvent.ACTION_MOVE -> {
                            if (isDraggingPointer) {
                                moveHandPointer(e.x - pointerTouchOffsetX, e.y - pointerTouchOffsetY)
                                return true
                            }
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            if (isDraggingPointer) {
                                isDraggingPointer = false
                                return true
                            }
                        }
                    }
                }

                gestureDetector.onTouchEvent(e)
                return false
            }

            override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) {
                if (e.pointerCount >= 2) {
                    scaleDetector.onTouchEvent(e)
                    return
                }
                if (isPointerEnabled && isDraggingPointer) {
                    when (e.actionMasked) {
                        MotionEvent.ACTION_MOVE -> {
                            moveHandPointer(e.x - pointerTouchOffsetX, e.y - pointerTouchOffsetY)
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            isDraggingPointer = false
                        }
                    }
                }
            }

            override fun onRequestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {}
        })

        binding.pdfCanvasContainer.setOnTouchListener { _, event ->
            if (event.pointerCount >= 2) {
                isDraggingPointer = false
                scaleDetector.onTouchEvent(event)
                return@setOnTouchListener true
            }
            if (isPointerEnabled) {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        if (isTouchOnHandPointer(event.x, event.y)) {
                            isDraggingPointer = true
                            pointerTouchOffsetX = event.x - binding.ivVirtualPointer.translationX
                            pointerTouchOffsetY = event.y - binding.ivVirtualPointer.translationY
                            return@setOnTouchListener true
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (isDraggingPointer) {
                            moveHandPointer(event.x - pointerTouchOffsetX, event.y - pointerTouchOffsetY)
                            return@setOnTouchListener true
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (isDraggingPointer) {
                            isDraggingPointer = false
                            return@setOnTouchListener true
                        }
                    }
                }
            }
            gestureDetector.onTouchEvent(event)
            false
        }
    }

    private fun isTouchOnHandPointer(x: Float, y: Float): Boolean {
        if (binding.ivVirtualPointer.visibility != View.VISIBLE) return false
        val pad = 28f
        val left = binding.ivVirtualPointer.translationX - pad
        val top = binding.ivVirtualPointer.translationY - pad
        val right = binding.ivVirtualPointer.translationX + binding.ivVirtualPointer.width + pad
        val bottom = binding.ivVirtualPointer.translationY + binding.ivVirtualPointer.height + pad
        return x in left..right && y in top..bottom
    }
