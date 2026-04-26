package com.blog.config;

import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class JacksonConfig {
    /**
     * 雪花算法生成的id太长了，js在解析的时候会导致精度丢失，需要转为String类型再返回
     * @return
     */
    @Bean
    public Jackson2ObjectMapperBuilderCustomizer jacksonLongToStringCustomizer() {
        return builder -> {
            //Long包装类转为String
            builder.serializerByType(Long.class, ToStringSerializer.instance);
            //long基本类型转为包装类
            builder.serializerByType(Long.TYPE, ToStringSerializer.instance);
        };
    }
}
