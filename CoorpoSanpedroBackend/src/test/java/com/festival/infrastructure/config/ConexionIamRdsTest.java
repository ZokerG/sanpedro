package com.festival.infrastructure.config;

import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.rds.RdsUtilities;
import software.amazon.awssdk.services.rds.model.GenerateAuthenticationTokenRequest;

import java.sql.DriverManager;

import static org.assertj.core.api.Assertions.assertThat;

/** En producción la base se usa por IAM (sin contraseña) con el driver de AWS: DB_URL=jdbc:aws-wrapper:postgresql://…?wrapperPlugins=iam */
class ConexionIamRdsTest {

    @Test
    void elDriverDeAwsAceptaLaUrlConPluginIam() throws Exception {
        Class.forName("software.amazon.jdbc.Driver");
        var driver = DriverManager.getDriver("jdbc:aws-wrapper:postgresql://db.ejemplo:5432/orbytek?wrapperPlugins=iam&iamRegion=us-east-2");
        assertThat(driver.getClass().getName()).isEqualTo("software.amazon.jdbc.Driver");
    }

    @Test
    void elSdkGeneraElTokenIamParaElUsuarioDeLaApp() {
        String token = RdsUtilities.builder()
                .region(Region.US_EAST_2)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("AKIAPRUEBA", "secreto-de-prueba")))
                .build()
                .generateAuthenticationToken(GenerateAuthenticationTokenRequest.builder()
                        .hostname("db.ejemplo").port(5432).username("orbytek_app").build());
        assertThat(token).startsWith("db.ejemplo:5432/?").contains("Action=connect").contains("DBUser=orbytek_app");
    }
}
