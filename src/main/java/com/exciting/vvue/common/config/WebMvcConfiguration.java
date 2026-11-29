package com.exciting.vvue.common.config;

import com.exciting.vvue.common.interceptor.AccessTokenInterceptor;
import com.exciting.vvue.common.interceptor.CoupleAccessInterceptor;
import com.exciting.vvue.common.interceptor.RefreshTokenInterceptor;
import java.util.Arrays;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.orm.jpa.support.OpenEntityManagerInViewInterceptor;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfiguration implements WebMvcConfigurer {

  private final List<String> JWT_EXCLUDE_PATTERNS = Arrays.asList(
      "/auth",
      "/auth/refresh-access-token"
  );
  private final List<String> SWAGGER_URL_PATTERNS = Arrays.asList(
      "/swagger-ui.html",   // Swagger UI 경로
      "/swagger-ui/**",
      "/v3/api-docs/**",     // Swagger JSON 경로
      "/swagger-resources/**",  // Swagger 자원 경로
      "/webjars/**"       // Swagger webjar 경로
  );

  private final AccessTokenInterceptor accessTokenInterceptor;
  private final RefreshTokenInterceptor refreshTokenInterceptor;

  private final CoupleAccessInterceptor coupleAccess;

  public WebMvcConfiguration(AccessTokenInterceptor accessTokenInterceptor,
      RefreshTokenInterceptor refreshTokenInterceptor, CoupleAccessInterceptor coupleAccess) {
    this.coupleAccess = coupleAccess;
    this.accessTokenInterceptor = accessTokenInterceptor;
    this.refreshTokenInterceptor = refreshTokenInterceptor;
  }

  @Bean
  public OpenEntityManagerInViewInterceptor viewEntityManager() {
    return new OpenEntityManagerInViewInterceptor();
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    // An event stream can outlive a page. Only normal requests need lazy view loading.
    registry.addWebRequestInterceptor(viewEntityManager())
        .excludePathPatterns("/notify/stream", "/invites/watch/**")
        .order(Integer.MIN_VALUE);
    registry.addInterceptor(accessTokenInterceptor)
        .excludePathPatterns(SWAGGER_URL_PATTERNS)
        .excludePathPatterns(JWT_EXCLUDE_PATTERNS); // 배열로 변환

    registry.addInterceptor(coupleAccess).addPathPatterns("/married/**", "/schedules/**", "/memory/**", "/memory-place/**");

    registry.addInterceptor(refreshTokenInterceptor)
        .excludePathPatterns(SWAGGER_URL_PATTERNS.toArray(new String[0])) // 배열로 변환
        .addPathPatterns("/auth/refresh-access-token");
  }

  @Override
  public void addCorsMappings(CorsRegistry registry) {
    registry.addMapping("/**")
        .allowedOriginPatterns("https://www.vvue.site",
            "http://localhost:3000") // Development environment
        .allowedMethods("*")
        .allowedHeaders("*")
        .exposedHeaders("Authorization", "refresh-token") // 필요한 경우 추가
        .allowCredentials(true);
  }

  @Override
  public void addResourceHandlers(ResourceHandlerRegistry registry) {
    registry.addResourceHandler("swagger-ui.html")
        .addResourceLocations("classpath:/META-INF/resources/");

    registry.addResourceHandler("/webjars/**")
        .addResourceLocations("classpath:/META-INF/resources/webjars/");
  }

}
