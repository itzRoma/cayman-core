package com.itzroma.cayman.service;

import com.itzroma.cayman.domain.entity.ClusterEntity;
import io.kubernetes.client.openapi.ApiClient;
import io.kubernetes.client.util.ClientBuilder;
import io.kubernetes.client.util.KubeConfig;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.io.StringReader;

import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;

@Component
public class KubernetesClientFactory {

    public ApiClient buildClient(ClusterEntity cluster) {
        try (var reader = new StringReader(cluster.getConfig())) {
            var kubeConfig = KubeConfig.loadKubeConfig(reader);
            return ClientBuilder.kubeconfig(kubeConfig).build();
        } catch (Exception e) {
            throw new ResponseStatusException(INTERNAL_SERVER_ERROR, "Invalid kubeconfig for cluster " + cluster.getName(), e);
        }
    }
}
