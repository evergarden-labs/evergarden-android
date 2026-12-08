package com.ysj.evergarden.ui.my

import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Test

/** 탈퇴 안내의 '**굵게**' 표시 */
class WithdrawTextTest {
  @Test
  fun `별표 두 개로 감싼 부분만 굵게`() {
    val text = boldMarked("작성자가 \"**탈퇴한 사용자**\"로 보여요.")
    assertEquals("작성자가 \"탈퇴한 사용자\"로 보여요.", text.text)
    val bold = text.spanStyles.single()
    assertEquals(FontWeight.Bold, bold.item.fontWeight)
    assertEquals("탈퇴한 사용자", text.text.substring(bold.start, bold.end))
  }

  @Test
  fun `별표가 없으면 그대로`() {
    val text = boldMarked("참여 중이던 남의 아카이브에서는 나가게 돼요.")
    assertEquals(0, text.spanStyles.size)
  }
}
