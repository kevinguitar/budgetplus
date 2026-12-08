package com.kevlina.budgetplus.speak.record.impl

import com.kevlina.budgetplus.feature.speak.record.SpeakToRecordStatus
import com.kevlina.budgetplus.feature.speak.record.impl.SmartSpeechParser
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The rule-based parser, used when the on-device LLM isn't available or is turned off.
 */
class SmartSpeechParserTest {

    // The amount can be anywhere

    @Test
    fun `amount at the start`() {
        assertParsed("$4.50 coffee", name = "coffee", price = 4.5)
    }

    @Test
    fun `amount in the middle`() {
        assertParsed("I paid $10 for the dinner", name = "I paid for the dinner", price = 10.0)
    }

    @Test
    fun `amount with a currency word in the middle`() {
        assertParsed("Spent 25 bucks on groceries", name = "Spent on groceries", price = 25.0)
    }

    @Test
    fun `amount with thousands separators`() {
        assertParsed(
            "Taxi to the airport cost me 1,250 dollars",
            name = "Taxi to the airport cost me",
            price = 1250.0
        )
    }

    @Test
    fun `amount with a currency code`() {
        assertParsed("Concert ticket 80 USD", name = "Concert ticket", price = 80.0)
    }

    @Test
    fun `amount with a prefixed currency code`() {
        assertParsed("NT$150 lunch box", name = "lunch box", price = 150.0)
    }

    @Test
    fun `amount followed by a sentence ending`() {
        assertParsed("Haircut 30.", name = "Haircut", price = 30.0)
    }

    // When there are several numbers

    @Test
    fun `the amount with a currency wins over the other numbers`() {
        assertParsed("$12 for 2 coffees", name = "for 2 coffees", price = 12.0)
    }

    @Test
    fun `the last currency amount wins`() {
        assertParsed("Was $20, paid $15 on sale", name = "Was $20, paid on sale", price = 15.0)
    }

    @Test
    fun `the last number wins without any currency`() {
        assertParsed("Room 302 laundry 8", name = "Room 302 laundry", price = 8.0)
    }

    // Chinese

    @Test
    fun `Chinese amount with a currency`() {
        assertParsed("早餐 85 元", name = "早餐", price = 85.0)
    }

    @Test
    fun `Chinese amount in the middle`() {
        assertParsed("花了150元吃晚餐", name = "花了吃晚餐", price = 150.0)
    }

    @Test
    fun `Chinese numerals`() {
        assertParsed("計程車兩百五十元", name = "計程車", price = 250.0)
    }

    @Test
    fun `Chinese numerals with a zero`() {
        assertParsed("便當一百零五元", name = "便當", price = 105.0)
    }

    @Test
    fun `Chinese numerals in the spoken shorthand`() {
        assertParsed("咖啡一百五塊", name = "咖啡", price = 150.0)
        assertParsed("手機一萬二元", name = "手機", price = 12_000.0)
    }

    @Test
    fun `Chinese numerals in a word are not an amount`() {
        assertParsed("一杯咖啡五十元", name = "一杯咖啡", price = 50.0)
    }

    @Test
    fun `Chinese numerals without a currency are not an amount`() {
        assertParsed("三明治", name = "三明治", price = null)
    }

    @Test
    fun `Chinese multiplier after the digits`() {
        assertParsed("房租1.5萬", name = "房租", price = 15_000.0)
    }

    @Test
    fun `Chinese currency name`() {
        assertParsed("訂房 200美元", name = "訂房", price = 200.0)
    }

    // Japanese and Korean

    @Test
    fun `Japanese yen`() {
        assertParsed("ランチ1,200円", name = "ランチ", price = 1200.0)
    }

    @Test
    fun `Japanese numerals`() {
        assertParsed("タクシー千五百円", name = "タクシー", price = 1500.0)
    }

    @Test
    fun `Korean won with a multiplier`() {
        assertParsed("점심 1만 원", name = "점심", price = 10_000.0)
    }

    @Test
    fun `Korean won`() {
        assertParsed("택시 15,000원", name = "택시", price = 15_000.0)
    }

    @Test
    fun `Korean numerals`() {
        assertParsed("커피 사천오백 원", name = "커피", price = 4500.0)
        assertParsed("월세 육십만원", name = "월세", price = 600_000.0)
    }

    @Test
    fun `Korean numerals separated by spaces`() {
        assertParsed("택시비 만 오천 원", name = "택시비", price = 15_000.0)
        assertParsed("이번 달 통신비 삼만 오천 원", name = "이번 달 통신비", price = 35_000.0)
        assertParsed("마트에서 장보기 십이만 삼천 원", name = "마트에서 장보기", price = 123_000.0)
    }

    @Test
    fun `Korean digits mixed with units`() {
        assertParsed("택시비 1만 5천 원", name = "택시비", price = 15_000.0)
        assertParsed("편의점에서 삼각김밥 2천 원", name = "편의점에서 삼각김밥", price = 2000.0)
    }

    @Test
    fun `Korean particle before the amount is not a numeral`() {
        // "이" is the subject particle of "커피값", not 2.
        assertParsed("커피값이 만 원", name = "커피값이", price = 10_000.0)
    }

    @Test
    fun `Korean word made of numerals before the amount`() {
        // "오이" is cucumber, not 5 and 2.
        assertParsed("오이 천 원", name = "오이", price = 1000.0)
    }

    @Test
    fun `Korean numerals within a word are not an amount`() {
        assertParsed("백화점에서 오만 원", name = "백화점에서", price = 50_000.0)
    }

    @Test
    fun `Chinese digits mixed with units`() {
        assertParsed("手機1萬5千元", name = "手機", price = 15_000.0)
    }

    // Without an amount

    @Test
    fun `no amount keeps the whole text as the name`() {
        assertParsed("Coffee with friends", name = "Coffee with friends", price = null)
    }

    // Categories

    @Test
    fun `mentioned category is picked`() {
        assertParsed(
            "Paid the rent 1200",
            name = "Paid the rent",
            price = 1200.0,
            category = "Rent",
            categories = listOf("Food", "Rent")
        )
    }

    @Test
    fun `mentioned category is picked regardless of the case`() {
        assertParsed(
            "Lunch at the FOOD court 12",
            name = "Lunch at the FOOD court",
            price = 12.0,
            category = "Food",
            categories = listOf("Food", "Daily")
        )
    }

    @Test
    fun `category is only picked as a whole word`() {
        assertParsed(
            "Gift for parents 50",
            name = "Gift for parents",
            price = 50.0,
            category = null,
            categories = listOf("Rent")
        )
    }

    @Test
    fun `category with an emoji is picked by its text`() {
        assertParsed(
            "Food truck 9",
            name = "Food truck",
            price = 9.0,
            category = "🍔 Food",
            categories = listOf("🍔 Food", "🚌 Transport")
        )
    }

    @Test
    fun `the most specific category is picked`() {
        assertParsed(
            "Fast food 8",
            name = "Fast food",
            price = 8.0,
            category = "Fast Food",
            categories = listOf("Food", "Fast Food")
        )
    }

    @Test
    fun `Chinese category is picked within the sentence`() {
        assertParsed(
            "交通費捷運30元",
            name = "交通費捷運",
            price = 30.0,
            category = "交通",
            categories = listOf("飲食", "交通")
        )
    }

    @Test
    fun `category is not inferred without a mention`() {
        assertParsed(
            "Dinner 10",
            name = "Dinner",
            price = 10.0,
            category = null,
            categories = listOf("Food", "Transport")
        )
    }

    private fun assertParsed(
        text: String,
        name: String,
        price: Double?,
        category: String? = null,
        categories: List<String> = emptyList(),
    ) {
        assertEquals(
            SpeakToRecordStatus.Success(name = name, price = price, category = category),
            SmartSpeechParser.parse(text, categories),
            "Parsing \"$text\""
        )
    }
}
