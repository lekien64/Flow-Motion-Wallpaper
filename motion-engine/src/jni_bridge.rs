use crate::engine::EngineState;
use jni::objects::{JClass, JFloatArray};
use jni::sys::{jfloat, jint, jlong, jfloatArray};
use jni::JNIEnv;
use std::ptr;

#[no_mangle]
pub extern "system" fn Java_com_flowmotion_MotionNative_nativeCreate(
    _env: JNIEnv, _class: JClass
) -> jlong {
    Box::into_raw(Box::new(EngineState::new())) as jlong
}

#[no_mangle]
pub extern "system" fn Java_com_flowmotion_MotionNative_nativeSetEffect(
    _env: JNIEnv, _class: JClass, handle: jlong, effect_id: jint
) {
    if handle == 0 { return; }
    let state = unsafe { &mut *(handle as *mut EngineState) };
    state.set_effect(effect_id);
}

#[no_mangle]
pub extern "system" fn Java_com_flowmotion_MotionNative_nativeUpdate(
    mut env: JNIEnv, _class: JClass, handle: jlong, delta_time: jfloat
) -> jfloatArray {
    if handle == 0 { return ptr::null_mut(); }
    let state = unsafe { &mut *(handle as *mut EngineState) };
    let p = state.update(delta_time);
    let values = [p.progress, p.intensity, p.center_x, p.center_y];
    match env.new_float_array(4) {
        Ok(array) => {
            let _ = env.set_float_array_region(&array, 0, &values);
            array.into_raw()
        }
        Err(_) => ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_flowmotion_MotionNative_nativeDestroy(
    _env: JNIEnv, _class: JClass, handle: jlong
) {
    if handle != 0 {
        unsafe { drop(Box::from_raw(handle as *mut EngineState)); }
    }
}
