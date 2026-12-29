package vn.docto.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Toàn bộ là dữ liệu giả, dựng theo dạng màn hình Facebook / Instagram / Threads.
class ContentFilterTest {

    @Test fun boQuaNutVaMenu() {
        listOf("Thích", "Bình luận", "Chia sẻ", "Theo dõi", "Xem thêm", "Được tài trợ", "Trang chủ",
            "Reply", "Follow", "Công khai", "Bạn đang nghĩ gì?").forEach {
            assertTrue(it, ContentFilter.isJunk(it))
        }
    }

    @Test fun boQuaSoDemVaGio() {
        listOf("1,2K lượt thích", "23 bình luận", "5 lượt chia sẻ", "3 giờ", "2 ngày", "Vừa xong",
            "Hôm qua lúc 10:20", "12 tháng 12 lúc 08:15", "15 phút", "4h", "120", "2,4 N",
            "1.234 likes", "Dec 12").forEach {
            assertTrue(it, ContentFilter.isJunk(it))
        }
    }

    @Test fun boQuaTenNguoiVaMoTaAnh() {
        assertTrue(ContentFilter.isJunk("Trần Thị Mai Anh"))
        assertTrue(ContentFilter.isJunk("Có thể là hình ảnh về 2 người và văn bản"))
        assertTrue(ContentFilter.isJunk("May be an image of 1 person"))
        assertTrue(ContentFilter.isJunk("#dulich #hanoi"))
        assertTrue(ContentFilter.isJunk("Nhóm Chạy Bộ Hà Nội", clickable = true))
    }

    @Test fun giuNoiDung() {
        assertFalse(ContentFilter.isJunk("Sáng nay chạy được 10 km quanh hồ, trời mát cực kỳ."))
        assertFalse(ContentFilter.isJunk("Đẹp quá!"))
        assertFalse(ContentFilter.isJunk("Ai biết quán phở nào ngon ở quận 3 không"))
    }

    @Test fun catPhanRacHaiDauCuaFacebook() {
        val raw = "Trần Văn Bình, 3 giờ, Công khai, Cuối tuần này cả nhà đi Đà Lạt, ai có gợi ý homestay không ạ?, Thích, Bình luận, Chia sẻ"
        assertEquals(listOf("Cuối tuần này cả nhà đi Đà Lạt, ai có gợi ý homestay không ạ?"), ContentFilter.clean(raw))
    }

    @Test fun boXemThemCuoiBai() {
        val out = ContentFilter.clean("Hôm nay mình muốn kể một chuyện khá dài về công việc… Xem thêm")
        assertEquals(listOf("Hôm nay mình muốn kể một chuyện khá dài về công việc"), out)
    }

    @Test fun boTenTaiKhoanInstagramDauChuThich() {
        val out = ContentFilter.clean("ban.gia_123 Một buổi chiều yên bình bên bờ biển Quy Nhơn")
        assertEquals(listOf("Một buổi chiều yên bình bên bờ biển Quy Nhơn"), out)
    }

    @Test fun manHinhThreadsGia() {
        val blocks = listOf(
            Block("Trang chủ", 0, 2300, 200, 2400, clickable = true),
            Block("ten_gia.99", 100, 300, 400, 350, clickable = true),
            Block("2 giờ", 420, 300, 500, 350),
            Block("Có ai thấy giá vàng tuần này tăng nhanh bất thường không? Mình đang phân vân.", 100, 360, 1000, 500),
            Block("Thích", 100, 520, 200, 560, clickable = true),
            Block("12", 210, 520, 260, 560),
            Block("Trả lời", 280, 520, 400, 560, clickable = true),
            Block("nguoi_khac", 100, 700, 400, 750, clickable = true),
            Block("1 ngày", 420, 700, 500, 750),
            Block("Tối nay ai đi xem bóng đá ở sân Mỹ Đình thì nhắn mình nhé.", 100, 760, 1000, 900),
        )
        assertEquals(
            listOf(
                "Có ai thấy giá vàng tuần này tăng nhanh bất thường không? Mình đang phân vân.",
                "Tối nay ai đi xem bóng đá ở sân Mỹ Đình thì nhắn mình nhé.",
            ),
            ContentFilter.pick(blocks),
        )
        // Chế độ chạm một bài: chỉ đọc bài thứ hai.
        assertEquals(
            listOf("Tối nay ai đi xem bóng đá ở sân Mỹ Đình thì nhắn mình nhé."),
            ContentFilter.pick(blocks, Block("", 0, 680, 1080, 950)),
        )
    }

    @Test fun khongDocHaiLanKhiKhungChuaCaBai() {
        val body = "Chia sẻ kinh nghiệm tiết kiệm: mỗi tháng để riêng 20% thu nhập ngay ngày nhận lương."
        val blocks = listOf(
            Block("Lê Gia, 5 giờ, $body, Thích, Bình luận", 0, 200, 1080, 900, clickable = true),
            Block("Lê Gia", 120, 210, 400, 260, clickable = true),
            Block(body, 40, 300, 1040, 500),
        )
        assertEquals(listOf(body), ContentFilter.pick(blocks))
    }

    @Test fun giuDongNganTrongBaiDai() {
        val raw = "Hôm nay, trời mưa to quá.\nĐẹp quá\nAi ở Hà Nội thì nhớ mang áo mưa khi ra đường nhé mọi người"
        assertEquals(
            listOf("Hôm nay, trời mưa to quá.", "Đẹp quá", "Ai ở Hà Nội thì nhớ mang áo mưa khi ra đường nhé mọi người"),
            ContentFilter.clean(raw),
        )
    }

    @Test fun khongCatChuThemTrongCau() {
        assertEquals(listOf("Cho mình xin thêm thông tin về khoá học này với ạ, cảm ơn nhiều"),
            ContentFilter.clean("Cho mình xin thêm thông tin về khoá học này với ạ, cảm ơn nhiều"))
    }

    @Test fun khongBoDauCauBatDauBangHomNay() {
        assertEquals(listOf("Hôm nay, mình học được một bài học quý về tiết kiệm"),
            ContentFilter.clean("Hôm nay, mình học được một bài học quý về tiết kiệm"))
    }

    @Test fun manHinhToanChuNganVanDocDuoc() {
        val blocks = listOf(
            Block("Trang chủ", 0, 2300, 200, 2400, clickable = true),
            Block("Giá vàng", 0, 100, 500, 160),
            Block("Tăng mạnh", 0, 200, 500, 260),
        )
        assertEquals(listOf("Giá vàng", "Tăng mạnh"), ContentFilter.pick(blocks))
    }

    // Facebook trên Fold mở (29/12): cột tab dọc bên trái có nhãn "Reels, Tab 2 trên 6"... Chữ bài là giả.
    @Test fun boCotTabBenTrai() {
        val tabs = listOf("Trang chủ, Tab 1 trên 6", "Reels, Tab 2 trên 6", "Bạn bè, Tab 3 trên 6",
            "Marketplace, tab 4 of 6", "Thông báo, 9 thông báo mới, Tab 5 trên 6", "Menu, Tab 6/6")
        val b = tabs.mapIndexed { i, t -> Block(t, 30, 200 + i * 120, 150, 300 + i * 120, true) } + listOf(
            Block("Chuyện quán phở sáng Chủ nhật", 280, 300, 1500, 360, false),
            Block("Sáng nay hai bố con ngồi ăn sáng ở quán quen đầu ngõ, trời se lạnh và quán đông hơn mọi khi.", 280, 400, 1500, 520, false),
        )
        val out = ContentFilter.pick(b)
        assertTrue(out.any { it.startsWith("Sáng nay hai bố con") })
        assertTrue(out.none { "tab" in it.lowercase() })
        // Chỉ có tab (không thấy bài): cũng không đọc nhãn tab
        assertTrue(ContentFilter.pick(b.take(6)).none { "tab" in it.lowercase() })
    }
}
