package com.console.framework.api;

/** Host-to-plugin lifecycle and request contract, version 1. */
interface IModuleService {
    boolean start();
    boolean stop();
    boolean ping();
    byte[] call(String method, in byte[] payload);
}
