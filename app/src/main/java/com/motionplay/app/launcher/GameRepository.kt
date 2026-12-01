package com.motionplay.app.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.Log
import com.motionplay.app.mapping.GamePreferences
import org.json.JSONArray
import org.json.JSONObject

data class AddedGame(
    val gameId: String,
    val packageName: String,
    val gameName: String
)

data class InstalledApp(
    val packageName: String,
    val appName: String,
    val appIcon: Drawable,
    val isGame: Boolean
)

class GameRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("motionplay_added_games", Context.MODE_PRIVATE)

    fun getAddedGames(): List<InstalledGame> {
        val jsonStr = prefs.getString("added_games_list", null)
        val gameEntries = mutableListOf<AddedGame>()

        if (jsonStr != null) {
            try {
                val jsonArray = JSONArray(jsonStr)
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    gameEntries.add(
                        AddedGame(
                            gameId = obj.getString("gameId"),
                            packageName = obj.getString("packageName"),
                            gameName = obj.getString("gameName")
                        )
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        } else {
            // Default initial games if none added yet
            val defaultGames = listOf(
                AddedGame("subway_surfers", "com.kiloo.subwaysurf", "Subway Surfers"),
                AddedGame("temple_run_2", "com.imangi.templerun2", "Temple Run 2"),
                AddedGame("into_the_dead", "com.pikpok.intothedead.free", "Into the Dead")
            )
            saveAddedGames(defaultGames)
            gameEntries.addAll(defaultGames)
        }

        val pm = context.packageManager
        return gameEntries.mapNotNull { entry ->
            try {
                val appInfo = pm.getApplicationInfo(entry.packageName, 0)
                val icon = pm.getApplicationIcon(appInfo)
                InstalledGame(
                    gameId = entry.gameId,
                    packageName = entry.packageName,
                    gameName = entry.gameName,
                    gameIcon = icon
                )
            } catch (e: Exception) {
                null
            }
        }
    }

    fun addGame(packageName: String, gameName: String) {
        val current = getAddedGames().toMutableList()
        if (current.any { it.packageName == packageName }) return

        val gameId = packageName.replace('.', '_')
        val addedList = current.map { AddedGame(it.gameId, it.packageName, it.gameName) }.toMutableList()
        addedList.add(AddedGame(gameId, packageName, gameName))
        saveAddedGames(addedList)
    }

    fun removeGame(gameId: String) {
        val current = getAddedGames()
        val filtered = current.filter { it.gameId != gameId }
        saveAddedGames(filtered.map { AddedGame(it.gameId, it.packageName, it.gameName) })
        GamePreferences(context).clearGame(gameId)
    }

    private fun saveAddedGames(games: List<AddedGame>) {
        val jsonArray = JSONArray()
        games.forEach { game ->
            val obj = JSONObject().apply {
                put("gameId", game.gameId)
                put("packageName", game.packageName)
                put("gameName", game.gameName)
            }
            jsonArray.put(obj)
        }
        prefs.edit().putString("added_games_list", jsonArray.toString()).apply()
    }

    fun getInstalledApplications(): List<InstalledApp> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        Log.d("GameRepository", "Total resolved launchable activities: ${resolveInfos.size}")

        val installedApps = mutableListOf<InstalledApp>()
        val seenPackages = mutableSetOf<String>()

        for (resolveInfo in resolveInfos) {
            try {
                val pkgName = resolveInfo.activityInfo.packageName
                if (pkgName == context.packageName) {
                    Log.d("GameRepository", "Excluded self package: $pkgName")
                    continue
                }
                if (!seenPackages.add(pkgName)) {
                    continue // Avoid duplicates if multiple launcher activities exist in one app
                }

                val appInfo = pm.getApplicationInfo(pkgName, 0)
                val appName = pm.getApplicationLabel(appInfo).toString()
                val appIcon = pm.getApplicationIcon(appInfo)

                val isCategoryGame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appInfo.category == ApplicationInfo.CATEGORY_GAME
                } else {
                    false
                }
                val isFlagGame = (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
                val pkgLower = pkgName.lowercase()
                val nameLower = appName.lowercase()
                val hasGameKeyword = pkgLower.contains("game") || pkgLower.contains("play") || pkgLower.contains("arcade") ||
                                     pkgLower.contains("surf") || pkgLower.contains("run") || pkgLower.contains("race") ||
                                     pkgLower.contains("puzzle") || pkgLower.contains("dead") || pkgLower.contains("odyssey") ||
                                     nameLower.contains("game") || nameLower.contains("play") || nameLower.contains("surf") ||
                                     nameLower.contains("run") || nameLower.contains("dead") || nameLower.contains("odyssey")

                val isGame = isCategoryGame || isFlagGame || hasGameKeyword

                Log.d("GameRepository", "Discovered app: $appName ($pkgName) | isGame: $isGame")

                installedApps.add(
                    InstalledApp(
                        packageName = pkgName,
                        appName = appName,
                        appIcon = appIcon,
                        isGame = isGame
                    )
                )
            } catch (e: Exception) {
                Log.e("GameRepository", "Error loading application info for resolveInfo", e)
            }
        }

        Log.d("GameRepository", "Total valid launchable apps loaded: ${installedApps.size}")
        return installedApps.sortedBy { it.appName }
    }
}
