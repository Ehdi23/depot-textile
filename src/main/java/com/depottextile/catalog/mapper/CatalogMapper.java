package com.depottextile.catalog.mapper;

import com.depottextile.catalog.ProductLabel;
import com.depottextile.catalog.SellableVariant;
import com.depottextile.catalog.dto.BrandResponse;
import com.depottextile.catalog.dto.CategoryResponse;
import com.depottextile.catalog.dto.ProductResponse;
import com.depottextile.catalog.dto.ProductSummaryResponse;
import com.depottextile.catalog.dto.ShelfLabelResponse;
import com.depottextile.catalog.dto.VariantResponse;
import com.depottextile.catalog.entity.Brand;
import com.depottextile.catalog.entity.Category;
import com.depottextile.catalog.entity.Product;
import com.depottextile.catalog.entity.ProductVariant;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface CatalogMapper {

    CategoryResponse toResponse(Category category);

    BrandResponse toResponse(Brand brand);

    VariantResponse toResponse(ProductVariant variant);

    ProductResponse toResponse(Product product);

    @Mapping(target = "categoryName", source = "category.name")
    @Mapping(target = "brandName", source = "brand.name")
    @Mapping(target = "variantCount", expression = "java(variantCount)")
    ProductSummaryResponse toSummary(Product product, @Context int variantCount);

    @Mapping(target = "productId", source = "product.id")
    @Mapping(target = "productReference", source = "product.reference")
    @Mapping(target = "productName", source = "product.name")
    @Mapping(target = "salePrice", source = "product.salePrice")
    @Mapping(target = "active", expression = "java(variant.isActive() && variant.getProduct().isActive())")
    SellableVariant toSellable(ProductVariant variant);

    ProductLabel toLabel(Product product);

    @Mapping(target = "variantId", source = "id")
    @Mapping(target = "qrContent", source = "id")
    @Mapping(target = "productReference", source = "product.reference")
    @Mapping(target = "productName", source = "product.name")
    @Mapping(target = "salePrice", source = "product.salePrice")
    ShelfLabelResponse toLabel(ProductVariant variant);
}
