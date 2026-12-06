package ca.freeview.android

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class StreamingSite(
    val id: String,
    val name: String,
    val url: String,
    val description: String,
    val region: String,
    val access: String
)

internal val streamingSites = listOf(
    StreamingSite("tubi", "Tubi", "https://tubitv.com/", "Movies and television series with advertising.", "Canada, United States and selected regions", "Free • ads"),
    StreamingSite("pluto", "Pluto TV", "https://pluto.tv/", "Live-style channels and on-demand movies and shows.", "Canada, United States, United Kingdom and selected regions", "Free • ads"),
    StreamingSite("plex", "Plex", "https://watch.plex.tv/", "Free ad-supported movies, shows and live channels.", "Multiple countries; catalogue varies", "Free • ads"),
    StreamingSite("cbcgem", "CBC Gem", "https://gem.cbc.ca/", "Canadian public broadcaster's shows, documentaries and selected live channels.", "Canada", "Free tier • ads"),
    StreamingSite("nfb", "National Film Board of Canada", "https://www.nfb.ca/", "Canadian documentaries, animation and feature films.", "Worldwide; some titles restricted", "Free"),
    StreamingSite("archive", "Internet Archive", "https://archive.org/details/movies", "Public-domain and openly shared films and video collections.", "Worldwide", "Free • check item rights"),
    StreamingSite("youtube", "YouTube – Free Movies", "https://www.youtube.com/feed/storefront", "Selected films and official channels; free catalogue varies by country.", "Country dependent", "Free selections • ads"),
    StreamingSite("kanopy", "Kanopy", "https://www.kanopy.com/", "Films and documentaries through participating libraries and universities.", "Participating libraries; country dependent", "Free with library access"),
    StreamingSite("hoopla", "hoopla", "https://www.hoopladigital.com/", "Movies and television through participating public libraries.", "Participating libraries in supported regions", "Free with library card"),
    StreamingSite("bbc", "BBC iPlayer", "https://www.bbc.co.uk/iplayer", "BBC television, films and documentaries.", "United Kingdom", "Free • UK access rules apply"),
    StreamingSite("channel4", "Channel 4", "https://www.channel4.com/", "British television, films and box sets.", "United Kingdom", "Free • account/region rules"),
    StreamingSite("itvx", "ITVX", "https://www.itv.com/", "British television, films and live channels.", "United Kingdom", "Free tier • ads"),
    StreamingSite("sbs", "SBS On Demand", "https://www.sbs.com.au/ondemand/", "Australian films, series and documentaries.", "Australia", "Free • ads"),
    StreamingSite("abciview", "ABC iview", "https://iview.abc.net.au/", "Australian public television, documentaries and children's programming.", "Australia", "Free")
)

@Composable
internal fun StreamingDirectory(
    favoriteIds: Set<String>,
    query: String,
    onFavorite: (String) -> Unit,
    onOpen: (String) -> Unit,
    onlyFavorites: Boolean = false,
    modifier: Modifier = Modifier
) {
    val sites = streamingSites.filter {
        (!onlyFavorites || it.id in favoriteIds) &&
            (query.isBlank() || it.name.contains(query, true) ||
                it.description.contains(query, true) || it.region.contains(query, true))
    }
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        item {
            Text("FREE STREAMING WEBSITES • ENGLISH", color = Color(0xFF66D9C2),
                fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text("Curated starting directory. Availability and catalogues vary by country.",
                color = Color(0xFFADB7C4), fontSize = 10.sp)
        }
        items(sites, key = { it.id }) { site ->
            Row(
                Modifier.fillMaxWidth().background(Color(0xFF1C222B), RoundedCornerShape(10.dp))
                    .clickable { onOpen(site.url) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(site.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(site.access, color = Color(0xFF66D9C2), fontSize = 10.sp,
                        fontWeight = FontWeight.Bold)
                    Text(site.description, color = Color(0xFFADB7C4), fontSize = 11.sp)
                    Text("Region: " + site.region, color = Color(0xFFADB7C4), fontSize = 10.sp)
                    Text(site.url, color = Color(0xFF66D9C2), fontSize = 9.sp)
                }
                Text(if (site.id in favoriteIds) "★" else "☆",
                    color = Color(0xFF66D9C2), fontSize = 24.sp,
                    modifier = Modifier.clickable { onFavorite(site.id) }.padding(start = 10.dp))
            }
        }
    }
}
