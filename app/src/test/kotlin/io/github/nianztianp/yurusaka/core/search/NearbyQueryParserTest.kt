package io.github.nianztianp.yurusaka.core.search

import org.junit.Assert.assertEquals
import org.junit.Test

class NearbyQueryParserTest {
    private fun nearby(what: String, where: String?) = ParsedQuery.Nearby(what, where)
    private fun parse(s: String) = NearbyQueryParser.parse(s)

    @Test fun atForm() = assertEquals(nearby("インド料理", "高田馬場駅"), parse("インド料理 @ 高田馬場駅"))
    @Test fun atFormWithoutSpaces() = assertEquals(nearby("インド料理", "高田馬場駅"), parse("インド料理@高田馬場駅"))
    @Test fun fullWidthAt() = assertEquals(nearby("インド料理", "高田馬場駅"), parse("インド料理 ＠ 高田馬場駅"))
    @Test fun ideographicSpaces() = assertEquals(nearby("インド料理", "高田馬場駅"), parse("インド料理　@　高田馬場駅"))
    @Test fun anchorMayContainSpaces() = assertEquals(nearby("カフェ", "新宿 三丁目駅"), parse("カフェ @ 新宿 三丁目駅"))
    @Test fun atWithoutAnchorUsesImplicit() = assertEquals(nearby("カフェ", null), parse("カフェ @"))
    @Test fun atWithoutKeywordIsPlainSearch() = assertEquals(ParsedQuery.Plain("高田馬場駅"), parse("@ 高田馬場駅"))

    @Test fun anchorFirst() = assertEquals(nearby("インド料理", "高田馬場駅"), parse("高田馬場駅の近く インド料理"))
    @Test fun anchorFirstWithParticle() = assertEquals(nearby("インド料理", "高田馬場駅"), parse("高田馬場駅の近くのインド料理"))
    @Test fun anchorFirstWithDe() = assertEquals(nearby("インド料理", "高田馬場駅"), parse("高田馬場駅の近くで インド料理"))
    @Test fun anchorLast() = assertEquals(nearby("インド料理", "高田馬場駅"), parse("インド料理 高田馬場駅の近く"))
    @Test fun anchorLastFullWidthSpace() = assertEquals(nearby("インド料理", "高田馬場駅"), parse("インド料理　高田馬場駅の近く"))
    @Test fun anchorLastTakesLastWord() = assertEquals(nearby("おいしい インド料理", "高田馬場駅"), parse("おいしい インド料理 高田馬場駅の近く"))
    @Test fun anchorLastWithTrailingDe() = assertEquals(nearby("インド料理", "高田馬場駅"), parse("インド料理 高田馬場駅の近くで"))
    @Test fun shuhenAndFukin() {
        assertEquals(nearby("カフェ", "渋谷駅"), parse("渋谷駅周辺のカフェ"))
        assertEquals(nearby("カフェ", "渋谷駅"), parse("渋谷駅付近 カフェ"))
    }
    @Test fun implicitAnchor() = assertEquals(nearby("カフェ", null), parse("近くのカフェ"))

    @Test fun singleWordBeforeMarkerIsPlain() = assertEquals(ParsedQuery.Plain("高田馬場駅の近く"), parse("高田馬場駅の近く"))
    @Test fun ordinaryQueryIsPlain() = assertEquals(ParsedQuery.Plain("高田馬場駅 インド料理"), parse("  高田馬場駅　インド料理 "))
    @Test fun blankIsPlain() = assertEquals(ParsedQuery.Plain(""), parse("   "))
}
