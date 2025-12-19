package com.custom.otp;

import java.util.Properties;
import org.apache.kafka.clients.producer.KafkaProducer;

public final class KafkaProducerProvider {

    private static volatile KafkaProducer<String, String> instance;

    private KafkaProducerProvider() {
        // prevent instantiation
    }

    private static volatile Properties config = new Properties();

    public static void configure(Properties newConfig) {
        config = newConfig;
        close(); // Close existing to force recreation with new config
    }

    public static KafkaProducer<String, String> getInstance() {
        if (instance == null) {
            synchronized (KafkaProducerProvider.class) {
                if (instance == null) {
                    instance = createProducer();
                }
            }
        }
        return instance;
    }

    private static KafkaProducer<String, String> createProducer() {
        Properties props = new Properties();

        // Defaults if not configured
        String bootstrap = config.getProperty("bootstrap.servers",
                System.getenv().getOrDefault("KAFKA_BOOTSTRAP_SERVERS", "kafka:9092"));
        props.put("bootstrap.servers", bootstrap);

        props.put("key.serializer", "org.apache.kafka.common.serialization.StringSerializer");
        props.put("value.serializer", "org.apache.kafka.common.serialization.StringSerializer");

        props.put("acks", config.getProperty("acks", System.getenv().getOrDefault("KAFKA_ACKS", "all")));
        props.put("retries", config.getProperty("retries", System.getenv().getOrDefault("KAFKA_RETRIES", "3")));

        return new KafkaProducer<>(props);
    }

    public static String getTopic() {
        return config.getProperty("otp.topic", System.getenv().getOrDefault("KAFKA_OTP_TOPIC", "otp_registrations"));
    }

    public static void close() {
        if (instance != null) {
            instance.close();
            instance = null;
        }
    }
}