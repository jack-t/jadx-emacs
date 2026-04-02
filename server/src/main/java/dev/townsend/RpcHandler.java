package dev.townsend;

import com.google.gson.JsonObject;

public interface RpcHandler {
    JsonObject handle(JsonObject params) throws Exception;
}
