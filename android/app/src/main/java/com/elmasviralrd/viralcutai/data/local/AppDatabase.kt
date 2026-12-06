package com.elmasviralrd.viralcutai.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/** Proyecto guardado automáticamente (sin marcas de agua obligatorias). */
@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val sourceName: String,
    val sourceUri: String?,      // Uri local del video original (si se importó del teléfono)
    val jobId: String?,          // Trabajo en el servidor (null = solo edición local)
    val clipDuration: String,
    val realityMode: Boolean,
    val createdAt: Long
)

/** Clip detectado por el servidor y guardado en el proyecto. */
@Entity(tableName = "saved_clips")
data class SavedClipEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val clipId: String,          // id del clip en el servidor
    val title: String,
    val startSeconds: Double,
    val endSeconds: Double,
    val score: Int,
    val reason: String,
    val localPath: String?,      // ruta del MP4 exportado en local (null = sin exportar)
    val renderedOnServer: Boolean
)

/** Exportación local realizada (para la pantalla Exportaciones). */
@Entity(tableName = "exports")
data class ExportEntity(
    @PrimaryKey val id: String,
    val clipTitle: String,
    val fileUri: String,
    val aspectRatio: String,
    val resolution: String,
    val createdAt: Long
)

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY createdAt DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun getProject(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface SavedClipDao {
    @Query("SELECT * FROM saved_clips WHERE projectId = :projectId ORDER BY score DESC")
    fun observeClips(projectId: String): Flow<List<SavedClipEntity>>

    @Query("SELECT * FROM saved_clips WHERE id = :id")
    suspend fun getClip(id: String): SavedClipEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(clips: List<SavedClipEntity>)

    @Query("UPDATE saved_clips SET localPath = :path WHERE id = :id")
    suspend fun setLocalPath(id: String, path: String)
}

@Dao
interface ExportDao {
    @Query("SELECT * FROM exports ORDER BY createdAt DESC")
    fun observeExports(): Flow<List<ExportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(export: ExportEntity)
}

@Database(
    entities = [ProjectEntity::class, SavedClipEntity::class, ExportEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun savedClipDao(): SavedClipDao
    abstract fun exportDao(): ExportDao
}
