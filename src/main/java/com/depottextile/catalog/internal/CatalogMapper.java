package com.depottextile.catalog.internal;

import com.depottextile.catalog.SellableVariant;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
interface CatalogMapper {

    CategoryResponse toResponse(Category category);

    BrandResponse toResponse(Brand brand);

    VariantResponse toResponse(ProductVariant variant);

    ProductResponse toResponse(Product product);

    @Mapping(target = "categoryName", source = "category.name")
    @Mapping(target = "brandName", source = "brand.name")
    ProductSummaryResponse toSummary(Product product);

    @Mapping(target = "productId", source = "product.id")
    @Mapping(target = "productReference", source = "product.reference")
    @Mapping(target = "productName", source = "product.name")
    @Mapping(target = "salePrice", source = "product.salePrice")
    @Mapping(target = "active", expression = "java(variant.isActive() && variant.getProduct().isActive())")
    SellableVariant toSellable(ProductVariant variant);

    @Mapping(target = "variantId", source = "id")
    @Mapping(target = "qrContent", source = "id")
    @Mapping(target = "productReference", source = "product.reference")
    @Mapping(target = "productName", source = "product.name")
    @Mapping(target = "salePrice", source = "product.salePrice")
    ShelfLabelResponse toLabel(ProductVariant variant);
}
