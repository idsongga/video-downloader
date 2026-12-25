#include <jni.h>
#include <stdint.h>
#include <lame.h>

static lame_t handle(jlong p) { return (lame_t)(intptr_t)p; }

JNIEXPORT jlong JNICALL Java_kr_bamaek_mp3converter_MainActivity_nativeInit(JNIEnv *env, jclass klass, jint rate, jint channels, jint bitrate) {
    lame_t l = lame_init();
    if (!l) return 0;
    lame_set_in_samplerate(l, rate);
    lame_set_out_samplerate(l, rate == 48000 ? 48000 : 44100);
    lame_set_num_channels(l, channels);
    lame_set_mode(l, channels == 1 ? MONO : JOINT_STEREO);
    lame_set_VBR(l, vbr_off);
    lame_set_brate(l, bitrate);
    lame_set_quality(l, 2);
    lame_set_bWriteVbrTag(l, 0);
    if (lame_init_params(l) < 0) { lame_close(l); return 0; }
    return (jlong)(intptr_t)l;
}
JNIEXPORT jint JNICALL Java_kr_bamaek_mp3converter_MainActivity_nativeEncode(JNIEnv *env, jclass klass, jlong p, jshortArray samples, jint frames, jint channels, jbyteArray output) {
    if (!p || frames <= 0 || (channels != 1 && channels != 2)) return -1;
    if (frames > (*env)->GetArrayLength(env, samples) / channels) return -1;
    int length = (*env)->GetArrayLength(env, output);
    if (length < (int)(1.25 * frames) + 7200) return -1;
    jshort* pcm = (*env)->GetShortArrayElements(env, samples, NULL);
    jbyte* mp3 = (*env)->GetByteArrayElements(env, output, NULL);
    if (!pcm || !mp3) {
        if (pcm) (*env)->ReleaseShortArrayElements(env, samples, pcm, JNI_ABORT);
        if (mp3) (*env)->ReleaseByteArrayElements(env, output, mp3, JNI_ABORT);
        return -1;
    }
    int rc = channels == 2
       ? lame_encode_buffer_interleaved(handle(p), pcm, frames, (unsigned char*)mp3, length)
       : lame_encode_buffer(handle(p), pcm, pcm, frames, (unsigned char*)mp3, length);
    (*env)->ReleaseShortArrayElements(env, samples, pcm, JNI_ABORT);
    (*env)->ReleaseByteArrayElements(env, output, mp3, 0);
    return rc;
}
JNIEXPORT jint JNICALL Java_kr_bamaek_mp3converter_MainActivity_nativeFlush(JNIEnv *env, jclass klass, jlong p, jbyteArray output) {
    if (!p) return -1;
    jbyte* mp3 = (*env)->GetByteArrayElements(env, output, NULL);
    if (!mp3) return -1;
    int rc = lame_encode_flush(handle(p), (unsigned char*)mp3, (*env)->GetArrayLength(env, output));
    (*env)->ReleaseByteArrayElements(env, output, mp3, 0);
    return rc;
}
JNIEXPORT void JNICALL Java_kr_bamaek_mp3converter_MainActivity_nativeClose(JNIEnv *env, jclass klass, jlong p) {
    if (p) lame_close(handle(p));
}
