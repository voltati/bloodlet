package it.goccia.voce

internal fun AudioSegments.replay(block:ShortArray,n:Int):Float {
    append(block,n)
    return cursor[2] // Blood computes the level while appending the block.
}
