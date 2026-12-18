package org.folio.edge.sip2.support.localstack;

import lombok.Getter;
import org.folio.s3.client.FolioS3Client;
import org.folio.s3.client.S3ClientFactory;
import org.folio.s3.client.S3ClientProperties;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.localstack.LocalStackContainer;
import org.testcontainers.utility.DockerImageName;

public class LocalStackContainerExtension implements BeforeAllCallback, AfterAllCallback {

  public static final String TEST_AWS_REGION = "us-east-1";
  public static final String TEST_BUCKET_NAME = "test-sip2";

  @Container
  private static final LocalStackContainer LOCALSTACK_CONTAINER =
      new LocalStackContainer(DockerImageName.parse("localstack/localstack:s3-community-archive"))
          .withServices("s3");

  @Getter
  private static FolioS3Client s3Client;

  @Override
  public void beforeAll(ExtensionContext context) {
    if (!LOCALSTACK_CONTAINER.isRunning()) {
      LOCALSTACK_CONTAINER.start();
    }

    var endpoint = LOCALSTACK_CONTAINER.getEndpoint().toString();

    System.setProperty("AWS_URL", endpoint);
    System.setProperty("AWS_REGION", TEST_AWS_REGION);
    System.setProperty("AWS_ACCESS_KEY_ID", LOCALSTACK_CONTAINER.getAccessKey());
    System.setProperty("AWS_SECRET_ACCESS_KEY", LOCALSTACK_CONTAINER.getSecretKey());
    System.setProperty("AWS_BUCKET", TEST_BUCKET_NAME);

    var s3ClientProperties = S3ClientProperties
        .builder()
        .endpoint(endpoint)
        .accessKey(LOCALSTACK_CONTAINER.getAccessKey())
        .secretKey(LOCALSTACK_CONTAINER.getSecretKey())
        .bucket(TEST_BUCKET_NAME)
        .region(TEST_AWS_REGION)
        .build();

    s3Client = S3ClientFactory.getS3Client(s3ClientProperties);
    s3Client.createBucketIfNotExists();
  }

  @Override
  public void afterAll(ExtensionContext context) {
    System.clearProperty("AWS_URL");
    System.clearProperty("AWS_REGION");
    System.clearProperty("AWS_ACCESS_KEY_ID");
    System.clearProperty("AWS_SECRET_ACCESS_KEY");
    System.clearProperty("AWS_BUCKET");
  }
}
