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

    // Bố cục thật của truyenmoi.app (29/12): tiêu đề lặp, cổng quảng cáo, mời nâng cấp Pro. Chữ truyện là giả.
    private val quangCao = listOf(
        "TRUYENMOI.APP", "Nâng cấp", "Trang chủ", "Truyện Giả Lập", "Chương 5", "Chương 5",
        "Từ ngày 31/12/2026, nghe truyện chỉ dành cho thành viên Pro", "Xem ›",
        "CAMEL CROWN SPORTS Mary Jane - Giày thời trang Affiliate", "Xem sản phẩm trên Shopee", "Xem bảng giá", "Bỏ qua, đọc tiếp",
        "Bạn có thể vuốt sang phải để quay về chương trước",
        "Trời vừa hửng sáng, tiếng gà gáy vọng lại từ cuối thôn, khói bếp bay lên lững lờ giữa những mái nhà tranh thấp.",
        "Người lữ khách dừng chân bên giếng, múc một gáo nước mát rồi ngồi xuống bậc đá, nhìn về phía con đường dài.",
        "Moi Pro", "Ẩn quảng cáo, nghe truyện không giới hạn và mở khoá toàn bộ quyền lợi cao cấp.", "Nâng cấp Pro",
        "Bạn thích truyện này?", "Hãy đánh giá truyện này để giúp Moier khác tìm kiếm truyện dễ dàng!",
        "Đánh giá", "Trước", "Báo lỗi", "Sau", "Purr Go Round", "Xếp mèo vào đúng nhà – game giải đố nhẹ nhàng, miễn phí", "Tải miễn phí",
    )

    @Test fun boQuaQuangCao() {
        assertTrue(StoryText.isStoryPage(quangCao))
        val c = StoryText.chapter(quangCao)!!
        assertEquals("Chương 5", c.title)
        assertEquals(2, c.paragraphs.size)
        assertTrue(c.paragraphs[0].startsWith("Trời vừa hửng sáng"))
        assertTrue(c.complete)
    }
}
