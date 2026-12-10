package com.example.meallog

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.meallog.ui.theme.MealLogTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MealLogComposeUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    // 1. UI 테스트: 음식 검색 및 카드 선택 상세 다이얼로그 열기 동작 확인
    @Test
    fun test1_foodSearchAndSelectionUI() {
        composeTestRule.setContent {
            MealLogTheme {
                FoodListScreen()
            }
        }

        // 검색창 존재 확인 및 "김치" 검색어 입력
        composeTestRule.onNodeWithText("음식 이름 검색...").assertExists()
        composeTestRule.onNodeWithText("음식 이름 검색...").performTextInput("김치")

        // 검색 필터링된 결과 카드("볶음밥_김치") 노출 확인
        composeTestRule.onNodeWithText("볶음밥_김치", substring = true).assertExists()

        // 검색된 카드 클릭하여 음식 선택 다이얼로그 팝업 열기
        composeTestRule.onNodeWithText("볶음밥_김치", substring = true).performClick()

        // 다이얼로그 내 "식사에 추가" 버튼 존재 확인
        composeTestRule.onNodeWithText("식사에 추가").assertExists()
    }

    // 2. UI 테스트: 하단 내비게이션 바 탭 전환 동작 확인
    @Test
    fun test2_bottomNavigationTabSwitchingUI() {
        composeTestRule.setContent {
            MealLogTheme {
                FoodListScreen()
            }
        }

        // 하단 내비게이션 바 탭 버튼 존재 확인
        composeTestRule.onNodeWithText("식사 작성").assertExists()
        composeTestRule.onNodeWithText("식사 분석").assertExists()

        // "식사 분석" 탭 클릭 동작
        composeTestRule.onNodeWithText("식사 분석").performClick()

        // 식사 분석 화면 안내 문구 존재 확인
        composeTestRule.onNodeWithText("최근 1개월간 저장된 식사 기록이 없습니다.", substring = true).assertExists()
    }
}
