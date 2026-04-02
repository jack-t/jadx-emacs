package jadx.server;

import com.google.gson.JsonObject;

public interface RpcHandler {
    JsonObject handle(JsonObject params) throws Exception;
}
