package com.ysj.evergarden.ui.auth

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import com.ysj.evergarden.designsystem.EG

/**
 * 이용약관 · 개인정보 처리방침 주소 — 원문은 iOS 저장소의 legal/ 폴더 (iOS `LegalLinks.swift`).
 * 공개 주소(GitHub Pages 등)가 정해지면 아래 두 줄만 채우면 돼요.
 * 비어 있으면 로그인 화면에서 링크 없이 글자만 보여요 (없는 주소로 보내지 않게)
 */
object LegalLinks {
  /** 이용약관 */
  val terms: String? = null
  /** 개인정보 처리방침 — Play Console에도 같은 주소를 적어요 */
  val privacy: String? = null

  /** "계속하면 이용약관 및 개인정보 처리방침에 동의하게 됩니다." — 주소가 있는 말만 링크로 */
  fun consentNotice(): AnnotatedString = buildAnnotatedString {
    append("계속하면 ")
    linked("이용약관", terms)
    append(" 및 ")
    linked("개인정보 처리방침", privacy)
    append("에 동의하게 됩니다.")
  }

  private fun AnnotatedString.Builder.linked(title: String, url: String?) {
    if (url == null) {
      append(title)
      return
    }
    val style = TextLinkStyles(SpanStyle(color = EG.greenText, textDecoration = TextDecoration.Underline))
    withLink(LinkAnnotation.Url(url, style)) { append(title) }
  }
}
