
package ru.tpu.welcomtpu;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class WelcomTPUApplication
{
    public static void main(String[] args)
    {
        SpringApplication.run(WelcomTPUApplication.class, args);
    }
}
