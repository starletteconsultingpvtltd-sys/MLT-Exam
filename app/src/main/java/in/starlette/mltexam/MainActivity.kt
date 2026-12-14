
package com.starlette.mltexam

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Purple = Color(0xFF7055D9)
private val Ink = Color(0xFF202033)
private val Muted = Color(0xFF77778A)
private val Canvas = Color(0xFFF7F6FC)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MltExamApp() }
    }
}

@Composable
fun MltExamApp() {
    var selected by remember { mutableStateOf("Home") }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Purple,
            onPrimary = Color.White,
            background = Canvas,
            surface = Color.White,
            onSurface = Ink
        )
    ) {
        Scaffold(
            containerColor = Canvas,
            bottomBar = {
                NavigationBar(containerColor = Color.White) {
                    listOf("Home", "Tests", "Results", "Profile").forEach { item ->
                        val icon = when (item) {
                            "Home" -> Icons.Default.Home
                            "Tests" -> Icons.Default.MenuBook
                            "Results" -> Icons.Default.BarChart
                            else -> Icons.Default.Person
                        }

                        NavigationBarItem(
                            selected = selected == item,
                            onClick = { selected = item },
                            icon = { Icon(icon, contentDescription = item) },
                            label = { Text(item) }
                        )
                    }
                }
            }
        ) { padding ->
            when (selected) {
                "Home" -> HomeScreen(
                    Modifier.padding(padding),
                    onBrowse = { selected = "Tests" }
                )
                "Tests" -> SimplePage(
                    "Test Series",
                    "Explore mock tests, practice sets and previous-year papers.",
                    Modifier.padding(padding)
                )
                "Results" -> SimplePage(
                    "My Results",
                    "Your submitted exam results and performance analysis will appear here.",
                    Modifier.padding(padding)
                )
                else -> SimplePage(
                    "My Profile",
                    "Student account and preferences.",
                    Modifier.padding(padding)
                )
            }
        }
    }
}

@Composable
private fun HomeScreen(
    modifier: Modifier = Modifier,
    onBrowse: () -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "MLT EXAM",
                        color = Purple,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )
                    Text(
                        "Prepare. Practice. Perform.",
                        color = Ink,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Medical Laboratory Technology",
                        color = Muted,
                        fontSize = 13.sp
                    )
                }

                Surface(
                    color = Color(0xFFECE7FF),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(
                        Icons.Default.Science,
                        null,
                        tint = Purple,
                        modifier = Modifier.padding(13.dp).size(28.dp)
                    )
                }
            }
        }

        item {
            Surface(
                color = Purple,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Your next goal starts here",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Build confidence with structured tests and detailed performance insights.",
                        color = Color.White.copy(alpha = .88f)
                    )
                    Button(
                        onClick = onBrowse,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Purple
                        )
                    ) {
                        Text("Explore Test Series")
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Default.ArrowForward, null)
                    }
                }
            }
        }

        item {
            Text(
                "Your learning dashboard",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("0", "Tests taken", Modifier.weight(1f))
                StatCard("--", "Accuracy", Modifier.weight(1f))
                StatCard("0", "Day streak", Modifier.weight(1f))
            }
        }

        item {
            Text(
                "Explore categories",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CategoryRow(
                    "Hematology",
                    "Blood cells, coagulation and disorders",
                    Icons.Default.Bloodtype
                )
                CategoryRow(
                    "Clinical Pathology",
                    "Urine, stool and body fluids",
                    Icons.Default.Science
                )
                CategoryRow(
                    "Microbiology",
                    "Bacteriology, virology and mycology",
                    Icons.Default.Biotech
                )
                CategoryRow(
                    "Biochemistry",
                    "Clinical chemistry and metabolism",
                    Icons.Default.MonitorHeart
                )
            }
        }

        item {
            Text("Coming up", color = Muted, fontSize = 12.sp)
            Text(
                "Sign in and connect to the live test catalogue in the next setup phase.",
                color = Ink
            )
        }
    }
}

@Composable
private fun StatCard(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier,
        color = Color.White,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 1.dp
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                value,
                color = Purple,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold
            )
            Text(label, color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun CategoryRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = Color(0xFFF0EDFF),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    icon,
                    null,
                    tint = Purple,
                    modifier = Modifier.padding(10.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, color = Ink)
                Text(subtitle, fontSize = 12.sp, color = Muted)
            }

            Icon(Icons.Default.ChevronRight, null, tint = Muted)
        }
    }
}

@Composable
private fun SimplePage(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            title,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = Ink
        )
        Text(subtitle, color = Muted)

        Surface(
            color = Color.White,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                "This module will be connected to the secure backend in the next phase.",
                Modifier.padding(18.dp),
                color = Ink
            )
        }
    }
}
