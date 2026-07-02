package com.transcripto.feature.transcripts.di

import com.transcripto.feature.transcripts.data.InMemoryTranscriptRepository
import com.transcripto.feature.transcripts.data.batch.SarvamBatchDataSource
import com.transcripto.feature.transcripts.domain.TranscriptRemoteDataSource
import com.transcripto.feature.transcripts.domain.TranscriptRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class TranscriptModule {

    @Binds
    @Singleton
    abstract fun bindTranscriptRemoteDataSource(
        impl: SarvamBatchDataSource
    ): TranscriptRemoteDataSource

    @Binds
    @Singleton
    abstract fun bindTranscriptRepository(
        impl: InMemoryTranscriptRepository
    ): TranscriptRepository
}
