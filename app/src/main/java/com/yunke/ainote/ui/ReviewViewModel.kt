package com.yunke.ainote.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yunke.ainote.data.AppDatabase
import com.yunke.ainote.data.NoteEntity
import com.yunke.ainote.data.ReviewCardEntity
import com.yunke.ainote.data.ReviewCardRepository
import com.yunke.ainote.data.ReviewRating
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ReviewViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.getInstance(app)
    private val repo = ReviewCardRepository(db.reviewCardDao(), db.noteDao())

    private val tick = MutableStateFlow(0L)

    /** 到期队列；tick 变化时按当前时间重新计算到期。 */
    val due: kotlinx.coroutines.flow.StateFlow<List<ReviewCardEntity>> = tick
        .flatMapLatest { repo.observeDue(System.currentTimeMillis()) }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val active: kotlinx.coroutines.flow.StateFlow<List<ReviewCardEntity>> = repo.observeActive()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    fun review(cardId: String, rating: ReviewRating) {
        viewModelScope.launch {
            repo.review(cardId, rating)
            tick.value = System.currentTimeMillis()
        }
    }

    fun delete(cardId: String) {
        viewModelScope.launch {
            repo.softDelete(cardId)
            tick.value = System.currentTimeMillis()
        }
    }

    /** 从一篇明文笔记成卡；加密笔记跳过（需先在详情页解锁）。返回新增数通过回调告知。 */
    fun generateForNote(note: NoteEntity, onDone: (Int) -> Unit) {
        viewModelScope.launch {
            val added = if (note.isEncrypted) 0 else repo.generateForNote(note)
            tick.value = System.currentTimeMillis()
            onDone(added)
        }
    }

    /** 批量从当前明文笔记成卡。 */
    fun generateFromNotes(notes: List<NoteEntity>, onDone: (Int) -> Unit) {
        viewModelScope.launch {
            var added = 0
            notes.filter { !it.isEncrypted }.forEach { added += repo.generateForNote(it) }
            tick.value = System.currentTimeMillis()
            onDone(added)
        }
    }

    suspend fun noteById(id: String): NoteEntity? = db.noteDao().getById(id)
}
