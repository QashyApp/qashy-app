package com.qashyapp.qashy.category

import com.qashyapp.qashy.logo.PickedImage
import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryLogoTest {
    private val storedImage = "image:old"
    private val picked = PickedImage("image:new", byteArrayOf(1))

    @Test
    fun `an icon or brand logo is kept as chosen`() {
        assertEquals("icon:star", safeLogo("icon:star", storedImage, null))
        assertEquals("logo:netflix", safeLogo("logo:netflix", "icon:cart", picked))
    }

    @Test
    fun `a picked image is kept with its bytes`() {
        assertEquals("image:new", safeLogo("image:new", "icon:cart", picked))
    }

    @Test
    fun `an image without bytes falls back to what the category had`() {
        assertEquals("icon:cart", safeLogo("image:new", "icon:cart", null))
        assertEquals(storedImage, safeLogo("image:new", storedImage, null))
        assertEquals("icon:more_horiz", safeLogo("image:new", null, null))
        assertEquals("icon:cart", safeLogo("image:new", "icon:cart", PickedImage("image:other", byteArrayOf(1))))
    }

    @Test
    fun `the category's own stored image is not rejected`() {
        assertEquals(storedImage, safeLogo(storedImage, storedImage, null))
    }
}
