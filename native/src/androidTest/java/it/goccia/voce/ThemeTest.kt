package it.goccia.voce

import android.graphics.*
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.sin

class ThemeTest {
    private val app=InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Goccia
    private val custom get()=app.resources.openRawResource(R.raw.custom_theme).bufferedReader().use { it.readText() }

    @Test fun packsAndDefaults() {
        val s=FloatArray(64)
        assertEquals(0,Core.call(-10,s,FloatArray(512)))
        assertEquals(1f,s[4])
        val template=ThemePack.parse(custom)
        assertEquals(4,template.home.material)
        assertNotEquals(template.home.effect,template.floating.effect)
        for(pack in app.themes.presets+template) {
            val clone=ThemePack.parse(pack.json.toString())
            assertEquals(pack.name,clone.name)
            for(skin in listOf(clone.home,clone.floating)) {
                val data=FloatArray(6900)
                skin.configure(data)
                assertTrue(data[91]>0)
            }
        }
        for(invalid in listOf("{}",custom.replace("custom","unknown"),
            custom.replace("12000","0"),custom.replace("\"open\"","\"execute\""),custom+"x")) {
            assertTrue(runCatching { ThemePack.parse(invalid) }.isFailure)
        }
    }

    @Test fun mixedMaterialsKeepDrawBuffersSeparate() {
        val b=FloatArray(12000)
        for(pack in app.themes.presets+ThemePack.parse(custom)) for(mini in listOf(false,true)) {
            val spec=if(mini) pack.floating else pack.home
            for(id in effects.indices) {
                if(spec.controls[7+id]==0f) continue
                val skin=Skin(JSONObject(spec.json).put("effect",effects[id]).toString())
                val s=FloatArray(6900)
                skin.configure(s)
                s[3]=mini.bit; s[4]=if(mini) 280f else 360f; s[5]=if(mini) 68f else 238f
                s[8]=1f
                Core.call(-1,s,b)
                repeat(36) { frame->
                    s[6]=frame*40f; s[9]=.7f; s[2]=if(frame in 2..21) 1f else 0f
                    s[13]=(frame in 17..21).bit
                    val end=Core.call(-2,s,b)
                    assertTrue(end in 3..5600)
                    val blocks=mutableListOf(0 until end)
                    for(k in 2 until end step 9) {
                        val at=b[k+1].toInt()
                        val count=b[k+2].toInt()
                        val block=when(b[k].toInt()) {
                            8 -> count until count+2*(at+1)*(at+1)
                            18,19,21,22 -> at until at+count
                            else -> continue
                        }
                        assertTrue(block.first>=0 && block.last<b.size)
                        assertTrue("${pack.name}/${effects[id]}: $block vs $blocks",
                            blocks.none { it.first<=block.last && block.first<=it.last })
                        blocks.add(block)
                    }
                }
            }
        }
    }

    @Test fun uninterruptedAndReversedMotion() {
        val b=FloatArray(12000)
        for(pack in app.themes.presets+ThemePack.parse(custom)) for(mini in listOf(false,true)) {
            val skin=if(mini) pack.floating else pack.home
            val s=FloatArray(6900)
            skin.configure(s)
            s[3]=mini.bit; s[4]=if(mini) 280f else 390f; s[5]=if(mini) 68f else 240f
            s[6]=59900f; s[8]=1f
            Core.call(-1,s,b)
            fun advance(n:Int) {
                repeat(n) {
                    s[6]=(s[6]+16f)%60000
                    val end=Core.call(-2,s,b)
                    assertTrue(end in 3..(if(skin.art==3) 2000 else 3600))
                    for(i in 0 until end step 1) assertTrue(b[i].isFinite())
                }
            }
            advance(1)
            s[2]=1f; s[12]=1f
            advance(8)
            val opening=s[15]
            assertTrue(opening>0f && opening<1f)
            s[2]=0f; advance(1)
            assertTrue(s[15]>0f && s[15]<=opening)
            s[2]=1f; advance(45)
            assertEquals(1f,s[15])
            s[13]=1f; advance(15)
            s[2]=0f; Core.call(-47,s,b); advance(10)
            assertTrue(s[15]>0f && s[15]<1f)
            assertEquals(1f,s[14])
            advance(((s[92]-160)/16).toInt()+6)
            assertEquals(0f,s[15]); assertTrue(s[14]>0f && s[14]<1f)
            val midway=s[14]
            Core.call(-9,s,b); advance(1)
            assertTrue(s[14]>=midway && s[14]<1f)
            advance(30); assertEquals(1f,s[14])
            s[8]=0f; Core.call(-47,s,b); advance(1); assertEquals(0f,s[14])
        }
    }

    // Optional deterministic comparison sheet. Capture only the app renderer,
    // with an artificial meter input, never a microphone or another app.
    @Test fun comparison() {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("frames")=="true")
        val all=InstrumentationRegistry.getArguments().getString("board")=="all"
        val dir=File(app.cacheDir,if(all) "all" else "comparison").apply { mkdirs() }
        val renderer=CanvasHost(app)
        val bitmap=Bitmap.createBitmap(1440,if(all) 1312 else 672,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(bitmap)
        val text=Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface=Typeface.create(app.resources.getFont(R.font.dmsans),700,false)
            textAlign=Paint.Align.CENTER
        }
        val b=FloatArray(12000)
        val skins=Array(if(all) 12 else 6) { i->
            val src=app.themes.presets[if(all) listOf(0,1,3,2)[i/3] else 0]
            val spec=if(all || i<3) src.home else src.floating
            Skin(JSONObject(spec.json).put("effect",effects[spec.variant(i%3)]).toString())
        }
        val states=Array(skins.size) { i->
            FloatArray(6900).also { s->
                skins[i].configure(s)
                val mini=!all && i>=3
                s[3]=mini.bit; s[4]=if(mini) 280f else 320f; s[5]=if(mini) 68f else if(all) 180f else 238f
                s[8]=1f; s[10]=if(mini) 88f else 0f
                Core.call(-1,s,b)
                if(mini) { s[14]=0f; Core.call(-9,s,b) }
            }
        }
        for(frame in 0 until 210) {
            bitmap.eraseColor(Color.BLACK)
            text.color=0xff15161c.toInt()
            if(!all) canvas.drawRect(0f,476f,1440f,672f,text)
            for(i in states.indices) {
                val s=states[i]
                val mini=!all && i>=3
                val left=(i%3)*480f
                s[2]=when(frame) { in 42..154 -> 1f; in 155..168 -> 2f; else -> 0f }
                s[11]=(frame in 36..154).bit; s[12]=(s[2]==1f).bit
                s[9]=if(s[2]==1f) .32f+.3f*sin(frame*.27f) else 0f
                s[6]=frame*1000f/30
                if(mini && frame==191) Core.call(-47,s,b)
                val end=Core.call(-2,s,b)
                assertTrue(end in 3..(if(skins[i].art==3) 2000 else 3600))
                canvas.save()
                canvas.translate(left+(if(mini) 30f else 0f),if(all) 52f+i/3*328f else if(mini) 533f else 83f)
                val scale=1.5f/app.resources.displayMetrics.density
                canvas.scale(scale,scale)
                renderer.draw(canvas,b,skins[i],s)
                canvas.restore()
                text.textSize=if(mini) 19f else if(all) 26f else 34f
                text.color=if(mini) 0xffb0b3c1.toInt() else if(all) skins[i].accent else Color.WHITE
                val title=if(mini) "NELLE ALTRE APP" else effectNames[skins[i].effect]
                canvas.drawText(title,left+240f,if(all) 39f+i/3*328f else if(mini) 516f else 66f,text)
            }
            File(dir,"%03d.png".format(frame)).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
        }
    }
}
