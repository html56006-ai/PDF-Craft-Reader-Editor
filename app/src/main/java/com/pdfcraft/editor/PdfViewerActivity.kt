private fun applyPointerColor() {
        when (pointerColorMode) {
            0 -> {
                binding.ivVirtualPointer.setColorFilter(Color.parseColor("#FF1744"))
                binding.btnPointerColor.text = "Red"
            }
            1 -> {
                binding.ivVirtualPointer.setColorFilter(Color.parseColor("#7F0000"))
                binding.btnPointerColor.text = "Dark Red"
            }
            else -> {
                binding.ivVirtualPointer.setColorFilter(Color.parseColor("#FFFFFF"))
                binding.btnPointerColor.text = "White"
            }
        }
    }
