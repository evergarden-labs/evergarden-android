package com.ysj.evergarden.planner

import com.ysj.evergarden.designsystem.EGTagTone
import com.ysj.evergarden.network.ApiJson
import com.ysj.evergarden.ui.planner.categoryTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaceModelsTest {
  @Test
  fun `관광공사 글의 태그 · 엔티티를 걷어내요`() {
    assertEquals("09:00~18:00\n(입장 마감 17:00)", TourText.clean("09:00~18:00<br>(입장 마감 17:00)"))
    assertEquals("연중무휴 & 설날", TourText.clean("<strong>연중무휴</strong> &amp; 설날"))
    assertEquals("가\n\n나", TourText.clean("가<br/><br /><BR><br>나"))
    assertNull(TourText.clean("  <br>  "))
    assertNull(TourText.clean(null))
  }

  @Test
  fun `분류 색과 거르기 칩`() {
    assertEquals(EGTagTone.GREEN, categoryTone("12"))
    assertEquals(EGTagTone.WARNING, categoryTone("39"))
    assertEquals(EGTagTone.NEUTRAL, categoryTone("32"))
    assertEquals(EGTagTone.NEUTRAL, categoryTone(null))
    assertEquals("전체" to null, PlaceCategory.filters.first())
    assertEquals(8, PlaceCategory.filters.size)
  }

  @Test
  fun `장소 상세 — 빈 사진 주소는 빼요`() {
    val json = """
      {"placeId":7,"contentId":"126508","contentTypeId":"12","title":"성산일출봉","thumbnailUrl":"",
       "lat":33.45,"lng":126.94,"region":{"code":"50130","name":"서귀포시","level":"SIGUNGU"},
       "addr":"제주특별자치도 서귀포시 성산읍","tel":null,"overview":"소개<br>둘째 줄",
       "imageUrls":["https://a/1.jpg","","  ","https://a/2.jpg"]}
    """.trimIndent()
    val detail = ApiJson.decodeFromString<PlaceDetail>(json)
    assertNull(detail.thumbnailUrl)
    assertEquals(listOf("https://a/1.jpg", "https://a/2.jpg"), detail.imageUrls)
    assertEquals(7L, detail.summary.placeId)
    assertEquals("서귀포시", detail.summary.region.name)
  }
}
