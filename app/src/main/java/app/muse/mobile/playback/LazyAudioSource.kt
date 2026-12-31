@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package app.muse.mobile.playback

import android.os.Handler
import android.os.Looper
import androidx.media3.common.*
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.source.*
import androidx.media3.exoplayer.upstream.Allocator
import app.muse.mobile.domain.*
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.android.asCoroutineDispatcher

/** Choose the parser AFTER URL resolution; opaque URIs cannot identify a manifest. */
internal class LazyAudioFactory(
    private val cache:java.io.File,
    private val router:StreamRouter,
    private val delegate:DefaultMediaSourceFactory
):MediaSource.Factory by delegate {
    override fun createMediaSource(mediaItem:MediaItem):MediaSource {
        val uri=requireNotNull(mediaItem.localConfiguration).uri
        val copy=offlinePath(cache,mediaItem.mediaId)
        if(uri.scheme=="content"){
            return delegate.createMediaSource(if(copy.isFile)mediaItem.buildUpon().setUri(android.net.Uri.fromFile(copy)).build() else mediaItem)
        }
        return LazyAudioSource(mediaItem,router,delegate,copy)
    }
}

internal fun Delivery.mime():String?=when(this){
    Delivery.HLS->MimeTypes.APPLICATION_M3U8
    Delivery.DASH->MimeTypes.APPLICATION_MPD
    Delivery.PROGRESSIVE_HTTP->null
}



private class LazyAudioSource(
    private val logical:MediaItem,
    private val router:StreamRouter,
    private val delegate:DefaultMediaSourceFactory,
    private val copy:java.io.File
):CompositeMediaSource<Unit>(){
    private var child:MediaSource?=null
    private var resolving:Job?=null
    private var failure:IOException?=null
    override fun getMediaItem()=logical
    override fun isSingleWindow()=true

    override fun prepareSourceInternal(listener:TransferListener?){
        super.prepareSourceInternal(listener)
        failure=null
        val playback=Handler(checkNotNull(Looper.myLooper())).asCoroutineDispatcher()
        resolving=CoroutineScope(playback).launch {
            try {
                val link=router.open(logical,copy)
                ensureActive()
                val playable=logical.buildUpon().setUri(link.url).setMimeType(link.delivery.mime()).build()
                val source=delegate.createMediaSource(playable)
                child=source
                prepareChildSource(Unit,source)
            }catch(cancel:CancellationException){throw cancel}
            catch(e:Exception){failure=IOException(e.explain(),e)}
        }
    }

    override fun onChildSourceInfoRefreshed(id:Unit,mediaSource:MediaSource,newTimeline:Timeline){
        // Keep the durable URI in the session, including after a retry.
        refreshSourceInfo(object:ForwardingTimeline(newTimeline){
            override fun getWindow(index:Int,window:Timeline.Window,projectionUs:Long):Timeline.Window =
                super.getWindow(index,window,projectionUs).apply{mediaItem=logical}
        })
    }
    override fun maybeThrowSourceInfoRefreshError(){
        failure?.let{throw it}
        super.maybeThrowSourceInfoRefreshError()
    }
    override fun createPeriod(id:MediaSource.MediaPeriodId,allocator:Allocator,startPositionUs:Long):MediaPeriod =
        checkNotNull(child).createPeriod(id,allocator,startPositionUs)
    override fun releasePeriod(mediaPeriod:MediaPeriod){checkNotNull(child).releasePeriod(mediaPeriod)}
    override fun releaseSourceInternal(){
        resolving?.cancel()

        super.releaseSourceInternal()
        child=null
        failure=null
    }
}
