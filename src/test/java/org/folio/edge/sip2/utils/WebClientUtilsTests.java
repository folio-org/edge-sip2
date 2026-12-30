package org.folio.edge.sip2.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.http.HttpHeaders;
import io.vertx.core.http.HttpServer;
import io.vertx.core.http.HttpServerOptions;
import io.vertx.core.net.KeyCertOptions;
import io.vertx.core.net.SelfSignedCertificate;
import io.vertx.ext.web.client.WebClient;
import io.vertx.junit5.VertxExtension;
import io.vertx.junit5.VertxTestContext;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import javax.net.ssl.SSLHandshakeException;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(VertxExtension.class)
public class WebClientUtilsTests {

  private static final String RESPONSE_MESSAGE = "<OK>";
  private static final Logger log = LogManager.getLogger();
  private static final String TRUST_STORE_PROPERTY = "javax.net.ssl.trustStore";
  private static final String TRUST_STORE_TYPE_PROPERTY = "javax.net.ssl.trustStoreType";
  private static final String TRUST_STORE_PASSWORD_PROPERTY =
      "javax.net.ssl.trustStorePassword";

  private Integer serverPort;
  private SelfSignedCertificate selfSignedCertificate;
  private String previousTrustStore;
  private String previousTrustStoreType;
  private String previousTrustStorePassword;

  @BeforeEach
  void setup() {
    serverPort = getAvailablePort();
    selfSignedCertificate = SelfSignedCertificate.create("localhost");
    previousTrustStore = System.getProperty(TRUST_STORE_PROPERTY);
    previousTrustStoreType = System.getProperty(TRUST_STORE_TYPE_PROPERTY);
    previousTrustStorePassword = System.getProperty(TRUST_STORE_PASSWORD_PROPERTY);
  }

  @AfterEach
  void tearDown() {
    restoreProperty(TRUST_STORE_PROPERTY, previousTrustStore);
    restoreProperty(TRUST_STORE_TYPE_PROPERTY, previousTrustStoreType);
    restoreProperty(TRUST_STORE_PASSWORD_PROPERTY, previousTrustStorePassword);
    serverPort = null;
    selfSignedCertificate = null;
  }

  @Test
  void testCreateWithUntrustedOutboundServerFailsTlsHandshake(
      Vertx vertx, VertxTestContext testContext) {
    createServerTlsOn(vertx, testContext, selfSignedCertificate.keyCertOptions())
        .onComplete(testContext.succeeding(server -> {
          WebClient webClient = WebClientUtils.create(vertx);
          webClient.getAbs("https://localhost:" + serverPort + "/")
              .send()
              .onComplete(ar -> {
                webClient.close();
                if (ar.succeeded()) {
                  testContext.failNow("Expected TLS handshake failure, got HTTP "
                      + ar.result().statusCode());
                  return;
                }
                try {
                  assertTrue(hasCause(ar.cause(), SSLHandshakeException.class),
                      "Expected SSLHandshakeException in cause chain, got: " + ar.cause());
                  testContext.completeNow();
                } catch (Throwable throwable) {
                  testContext.failNow(throwable);
                }
              });
        }));
  }

  @Test
  void testCreateWithServerTrustedByJvmTrustStoreSucceeds(
      Vertx vertx, VertxTestContext testContext) throws Exception {
    configureJvmTrustStore();

    createServerTlsOn(vertx, testContext, selfSignedCertificate.keyCertOptions())
        .onComplete(testContext.succeeding(server -> {
          WebClient webClient = WebClientUtils.create(vertx);
          webClient.getAbs("https://localhost:" + serverPort + "/")
              .send()
              .onComplete(testContext.succeeding(response -> {
                assertEquals(200, response.statusCode());
                assertEquals(RESPONSE_MESSAGE, response.bodyAsString());
                webClient.close();
                testContext.completeNow();
              }));
        }));
  }

  @Test
  void testCreateWithTrustedJvmTrustStoreAndWrongHostnameFailsHostnameVerification(
      Vertx vertx, VertxTestContext testContext) throws Exception {
    configureJvmTrustStore();

    createServerTlsOn(vertx, testContext, selfSignedCertificate.keyCertOptions())
        .onComplete(testContext.succeeding(server -> {
          WebClient webClient = WebClientUtils.create(vertx);
          webClient.getAbs("https://127.0.0.1:" + serverPort + "/")
              .send()
              .onComplete(ar -> {
                webClient.close();
                if (ar.succeeded()) {
                  testContext.failNow("Expected TLS hostname verification failure, got HTTP "
                      + ar.result().statusCode());
                  return;
                }
                try {
                  assertTrue(hasCause(ar.cause(), SSLHandshakeException.class),
                      "Expected SSLHandshakeException in cause chain, got: " + ar.cause());
                  testContext.completeNow();
                } catch (Throwable throwable) {
                  testContext.failNow(throwable);
                }
              });
        }));
  }

  private void configureJvmTrustStore() throws Exception {
    String password = "changeit";
    Path trustStore = createTrustStoreFrom(selfSignedCertificate, password);
    System.setProperty(TRUST_STORE_PROPERTY, trustStore.toString());
    System.setProperty(TRUST_STORE_TYPE_PROPERTY, "PKCS12");
    System.setProperty(TRUST_STORE_PASSWORD_PROPERTY, password);
  }

  private static boolean hasCause(Throwable throwable,
      Class<? extends Throwable> expectedType) {
    Throwable current = throwable;
    while (current != null) {
      if (expectedType.isInstance(current)) {
        return true;
      }
      current = current.getCause();
    }
    return false;
  }

  private static void restoreProperty(String key, String value) {
    if (value == null) {
      System.clearProperty(key);
    } else {
      System.setProperty(key, value);
    }
  }

  private static Path createTrustStoreFrom(SelfSignedCertificate certificate, String password)
      throws Exception {
    KeyStore keyStore = KeyStore.getInstance("PKCS12");
    keyStore.load(null, password.toCharArray());

    CertificateFactory factory = CertificateFactory.getInstance("X.509");
    try (InputStream certStream = Files.newInputStream(Path.of(certificate.certificatePath()))) {
      Certificate cert = factory.generateCertificate(certStream);
      keyStore.setCertificateEntry("alias", cert);
    }

    Path temp = Files.createTempFile("sip2-truststore-", ".p12");
    temp.toFile().deleteOnExit();
    try (OutputStream out = Files.newOutputStream(temp)) {
      keyStore.store(out, password.toCharArray());
    }
    return temp;
  }

  private Future<HttpServer> createServerTlsOn(Vertx vertx, VertxTestContext testContext,
      KeyCertOptions keyCertOptions) {
    final HttpServerOptions httpServerOptions = new HttpServerOptions()
        .setPort(serverPort)
        .setSsl(true)
        .setKeyCertOptions(keyCertOptions);

    return vertx.createHttpServer(httpServerOptions)
        .requestHandler(req -> req.response()
            .putHeader(HttpHeaders.CONTENT_TYPE, "text/plain")
            .end(RESPONSE_MESSAGE))
        .listen(serverPort)
        .onSuccess(server -> log.info("Server started on port: {}", serverPort))
        .onFailure(testContext::failNow);
  }

  private static int getAvailablePort() {
    do {
      try (ServerSocket socket = new ServerSocket(0)) {
        return socket.getLocalPort();
      } catch (IOException e) {
        // ignore
      }
    } while (true);
  }
}
