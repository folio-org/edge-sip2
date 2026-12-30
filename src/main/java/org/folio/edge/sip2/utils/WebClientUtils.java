package org.folio.edge.sip2.utils;

import io.vertx.core.Vertx;
import io.vertx.ext.web.client.WebClient;
import io.vertx.ext.web.client.WebClientOptions;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class WebClientUtils {

  private static final Logger log = LogManager.getLogger(WebClientUtils.class);

  private WebClientUtils() {
  }

  /**
   * Create a WebClient that uses the JVM default TLS configuration.
   *
   * <p>Outbound HTTPS requests use the JVM default truststore and normal
   * hostname verification. Server-side TLS configured under
   * {@code netServerOptions} is not used here.</p>
   *
   * @param vertx instance
   * @return WebClient
   */
  public static WebClient create(Vertx vertx) {
    log.info("create:: Creating WebClient with JVM default TLS truststore...");
    return WebClient.create(vertx, new WebClientOptions());
  }
}
