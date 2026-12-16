package com.console.framework.api;

oneway interface IResultCallback {
    void onResult(int code, String message, in byte[] data);
}
