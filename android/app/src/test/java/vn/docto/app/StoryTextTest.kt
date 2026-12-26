package vn.docto.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Dữ liệu giả, dựng theo bố cục trang chương truyện.
class StoryTextTest {
    private val page = listOf(
        "Trang chủ", "Thể loại", "Phiên bản mới dành riêng cho thành viên", "Dùng thử",
        "Truyện Giả Lập", "Chương trước", "Chương sau",
        "Chương 12: Gió Núi",
        "Sáng sớm, sương còn phủ kín con đường mòn dẫn lên đỉnh núi phía sau làng nhỏ ven sông.",
        "Cậu bé khoác chiếc áo cũ, lặng lẽ bước đi, trong lòng nghĩ về lời dặn của người thầy già.",
        "Gió thổi.",
        "Chương trước", "Chương sau", "Đánh giá", "Báo lỗi",
    )

    @Test fun nhanTrangTruyen() { assertTrue(StoryText.isStoryPage(page)) }

    @Test fun layNoiDungChuong() {
        val c = StoryText.chapter(page)!!
        assertEquals("Chương 12: Gió Núi", c.title)
        assertEquals(3, c.paragraphs.size)
        assertEquals("Gió thổi.", c.paragraphs.last())
        assertTrue(c.complete)
    }

    @Test fun chuaThayCuoiChuongThiChuaXong() {
        val c = StoryText.chapter(page.take(10))!!
        assertEquals(2, c.paragraphs.size)
        assertTrue(!c.complete)
    }
}
