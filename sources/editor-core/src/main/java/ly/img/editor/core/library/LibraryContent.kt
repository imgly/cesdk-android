package ly.img.editor.core.library

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import ly.img.editor.core.R
import ly.img.editor.core.library.LibraryCategory.Companion.sourceTypes
import ly.img.editor.core.library.data.AssetSourceType
import ly.img.editor.core.library.data.UploadAssetSourceType

/**
 * Each [LibraryCategory] has a [LibraryContent] that is used to render the UI of the category. There are 2 different content types:
 * [LibraryContent.Sections] and [LibraryContent.Grid]. Sections are used to render preview sections vertically while Grid is used to render assets in a grid view.
 * Each section can be recursively expanded into another [LibraryContent.Sections] or into [LibraryContent.Grid].
 */
@Stable
sealed interface LibraryContent {
    /**
     * First subtype of [LibraryContent]. It is used to vertically render preview [sections].
     *
     * @param titleRes the string resource of the content's title. It will be rendered on top of the content.
     * @param sections the list of sections that are rendered vertically.
     */
    @Immutable
    data class Sections(
        @StringRes val titleRes: Int,
        val sections: List<Section>,
    ) : LibraryContent

    /**
     * Second subtype of [LibraryContent]. It is used to render the assets of [sourceType] as a grid.
     *
     * @param titleRes the string resource of the content's title. It will be rendered on top of the content.
     * @param sourceType the asset source whose assets should be rendered in the grid.
     * @param groups the list of groups that are used to filter the elements of the asset source. If null, no filtering will occur
     * and all the assets of the [sourceType] will be displayed. Check [ly.img.engine.AssetSource.getGroups] for more information.
     * @param perPage the number of elements that should loaded on each page.
     * @param assetType the type of assets in this source.
     * @param title the plain string title of the content. When set, it takes precedence over [titleRes]. It is used for titles
     * that are resolved at runtime, i.e. for sections expanded from asset groups via [Section.groupTitleKeyPrefix].
     */
    @Immutable
    data class Grid(
        @StringRes val titleRes: Int,
        val sourceType: AssetSourceType,
        val groups: List<String>? = null,
        val perPage: Int = 20,
        val assetType: AssetType,
        val title: String? = null,
    ) : LibraryContent

    /**
     * This class configures each section in the [Sections].
     *
     * @param titleRes the string resource of the section's title. It will be rendered on top of the section. If null, the header will not
     * be rendered.
     * @param sourceTypes the list of sources that are used to load the assets. It should contain at least 1 source.
     * @param excludedPreviewSourceTypes the list of sources to be excluded from preview. Note that these will not be excluded from the total count.
     * @param groups the list of groups that are used to filter the elements of the asset source. Note that it can be set to a
     * non-null value only in case [sourceTypes] contains a single source. If null, no filtering will occur and all the assets of
     * [sourceTypes] will be displayed. Check [ly.img.engine.AssetSource.getGroups] for more information.
     * @param addGroupedSubSections if true, the section will be constructed of vertically aligned subsections based on the
     * available groups of the source. If the source reports no groups, the section falls back to a single flat section.
     * Note that when the flag is set, then [sourceTypes] should contain a single element and
     * [groups] should be null as group filtering contradicts to displaying all grouped subsections. Also note that instead of
     * rendering a single section with subsections you may decide to add multiple sections, each containing a single group filter.
     * The result will be identical.
     * @param showUpload whether upload button should be displayed. It makes sense to display this button only if section contains
     * a single source in [sourceTypes] with type [UploadAssetSourceType]. However, you can customize and provide your own logic.
     * @param count the number of assets in the horizontal list.
     * @param assetType the type of assets in this section.
     * @param expandContent the content that should be displayed when the section is expanded. By default, it will expand to a grid
     * and will display the assets of the first source in [sourceTypes], however, you may decide to show another page of sections
     * (i.e. each item of [sourceTypes] as a separate section) before displaying the final grid. Check [LibraryCategory.getElements]
     * for an example of recursion.
     */
    @Immutable
    data class Section(
        @StringRes val titleRes: Int? = null,
        val sourceTypes: List<AssetSourceType>,
        val excludedPreviewSourceTypes: List<AssetSourceType>? = null,
        val groups: List<String>? = null,
        val addGroupedSubSections: Boolean = false,
        /**
         * Optional localization-key prefix for sections expanded from asset groups
         * ([addGroupedSubSections]). When set, each group section's title resolves the string
         * resource named "<prefix><group>" (e.g. prefix
         * "ly_img_editor_asset_library_section_text_style_presets_" + group "paragraphDefault" resolves
         * "ly_img_editor_asset_library_section_text_style_presets_paragraphDefault"). Library-shipped
         * strings merge into the app resource namespace at build time and are found without
         * additional configuration; a consuming app may add its own strings for new groups.
         * Falls back to the raw group id when no such resource exists. When null, expanded sections
         * keep this section's [titleRes]. Only meaningful when [addGroupedSubSections] is true.
         */
        val groupTitleKeyPrefix: String? = null,
        val showUpload: Boolean = sourceTypes.size == 1 && sourceTypes[0] is UploadAssetSourceType,
        val count: Int = 10,
        val assetType: AssetType,
        val expandContent: LibraryContent? = Grid(
            titleRes = requireNotNull(titleRes),
            sourceType = sourceTypes[0],
            groups = groups,
            assetType = assetType,
        ),
    ) {
        init {
            require(sourceTypes.isNotEmpty()) {
                "Number of sources should be at least 1."
            }
            require(groups == null || sourceTypes.size == 1) {
                "If specifying a groupIndex, number of sources should be 1."
            }
            require(groups == null || addGroupedSubSections.not()) {
                "If addGroupSubSections is true, then there should not be filtering by groups."
            }
            require(showUpload.not() || (sourceTypes.size == 1 && sourceTypes[0] is UploadAssetSourceType)) {
                "If upload button should be visible, then sources should contain only 1 UploadAssetSourceType."
            }
        }
    }

    companion object {
        /**
         * Returns the default video content, optionally including the system gallery section.
         */
        fun videos(includeSystemGallery: Boolean = true): Sections {
            val sections = buildList {
                add(
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_videos,
                        sourceTypes = listOf(AssetSourceType.Videos),
                        assetType = AssetType.Video,
                    ),
                )
                if (includeSystemGallery) {
                    add(
                        Section(
                            titleRes = R.string.ly_img_editor_asset_library_section_gallery,
                            sourceTypes = listOf(AssetSourceType.GalleryVideo),
                            assetType = AssetType.Video,
                        ),
                    )
                }
            }
            return Sections(
                titleRes = R.string.ly_img_editor_asset_library_title_videos,
                sections = sections,
            )
        }

        val Video: Sections
            get() = videos(includeSystemGallery = true)

        /**
         * The default content for displaying audio assets.
         */
        val Audio by lazy {
            Sections(
                titleRes = R.string.ly_img_editor_asset_library_title_audio,
                sections = listOf(
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_audio,
                        sourceTypes = listOf(AssetSourceType.Audio),
                        count = 3,
                        assetType = AssetType.Audio,
                    ),
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_audio_uploads,
                        sourceTypes = listOf(AssetSourceType.AudioUploads),
                        count = 3,
                        assetType = AssetType.Audio,
                    ),
                ),
            )
        }

        /**
         * Returns the default image content, optionally including the system gallery section.
         */
        fun images(includeSystemGallery: Boolean = true): Sections {
            val sections = buildList {
                add(
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_images,
                        sourceTypes = listOf(AssetSourceType.Images),
                        assetType = AssetType.Image,
                    ),
                )
                if (includeSystemGallery) {
                    add(
                        Section(
                            titleRes = R.string.ly_img_editor_asset_library_section_gallery,
                            sourceTypes = listOf(AssetSourceType.GalleryImage),
                            assetType = AssetType.Image,
                        ),
                    )
                }
            }
            return Sections(
                titleRes = R.string.ly_img_editor_asset_library_title_images,
                sections = sections,
            )
        }

        val Images: Sections
            get() = images(includeSystemGallery = true)

        /**
         * The plain text section: one sub-section per asset group (default / elegant / modernTech)
         * of the `ly.img.text` source, titled via the derived localization keys
         * (ly_img_editor_asset_library_section_text_style_presets_<group>), falling back to the raw
         * group id when a group has no translation.
         */
        internal val plainTextSection by lazy {
            Section(
                // Fallback title, used only if the source reports no groups.
                titleRes = R.string.ly_img_editor_asset_library_section_plain_text,
                sourceTypes = listOf(AssetSourceType.TextPlain),
                addGroupedSubSections = true,
                groupTitleKeyPrefix = "ly_img_editor_asset_library_section_text_style_presets_",
                assetType = AssetType.TextStylePreset,
            )
        }

        /**
         * The flat plain text row whose "See All" opens the grouped overview ([plainTextSection]).
         */
        internal val plainTextFlatSection by lazy {
            Section(
                titleRes = R.string.ly_img_editor_asset_library_section_plain_text,
                sourceTypes = listOf(AssetSourceType.TextPlain),
                assetType = AssetType.TextStylePreset,
                expandContent = Sections(
                    titleRes = R.string.ly_img_editor_asset_library_section_plain_text,
                    sections = listOf(plainTextSection),
                ),
            )
        }

        /**
         * The decorative text styles section.
         */
        internal val textStylesSection by lazy {
            Section(
                titleRes = R.string.ly_img_editor_asset_library_section_text_styles,
                sourceTypes = listOf(AssetSourceType.TextStyles),
                assetType = AssetType.TextStylePreset,
            )
        }

        /**
         * The curved text section.
         */
        internal val curvedTextSection by lazy {
            Section(
                titleRes = R.string.ly_img_editor_asset_library_section_curve_text,
                sourceTypes = listOf(AssetSourceType.TextCurves),
                assetType = AssetType.TextStylePreset,
            )
        }

        /**
         * The default content for displaying text assets.
         */
        val Text by lazy {
            Sections(
                titleRes = R.string.ly_img_editor_asset_library_title_text,
                sections = listOf(
                    plainTextFlatSection,
                    textStylesSection,
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_text_designs,
                        sourceTypes = listOf(AssetSourceType.TextDesigns),
                        assetType = AssetType.TextStylePreset,
                    ),
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_custom_text_designs,
                        sourceTypes = listOf(AssetSourceType("ly.img.text.designs.custom")),
                        assetType = AssetType.TextStylePreset,
                    ),
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_font_combinations,
                        sourceTypes = listOf(AssetSourceType.TextComponents),
                        assetType = AssetType.TextComponent,
                    ),
                    curvedTextSection,
                ),
            )
        }

        /**
         * The default content for displaying shape assets.
         */
        val Shapes by lazy {
            Sections(
                titleRes = R.string.ly_img_editor_asset_library_title_shapes,
                sections = listOf(
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_filled,
                        sourceTypes = listOf(AssetSourceType.Shapes),
                        groups = listOf("filled"),
                        assetType = AssetType.Shape,
                    ),
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_outline,
                        sourceTypes = listOf(AssetSourceType.Shapes),
                        groups = listOf("outline"),
                        assetType = AssetType.Shape,
                    ),
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_gradient,
                        sourceTypes = listOf(AssetSourceType.Shapes),
                        groups = listOf("gradient"),
                        assetType = AssetType.Shape,
                    ),
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_image,
                        sourceTypes = listOf(AssetSourceType.Shapes),
                        groups = listOf("image"),
                        assetType = AssetType.Shape,
                    ),
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_abstract_filled,
                        sourceTypes = listOf(AssetSourceType.Shapes),
                        groups = listOf("abstract-filled"),
                        assetType = AssetType.Shape,
                    ),
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_abstract_outline,
                        sourceTypes = listOf(AssetSourceType.Shapes),
                        groups = listOf("abstract-outline"),
                        assetType = AssetType.Shape,
                    ),
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_abstract_gradient,
                        sourceTypes = listOf(AssetSourceType.Shapes),
                        groups = listOf("abstract-gradient"),
                        assetType = AssetType.Shape,
                    ),
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_abstract_image,
                        sourceTypes = listOf(AssetSourceType.Shapes),
                        groups = listOf("abstract-image"),
                        assetType = AssetType.Shape,
                    ),
                ),
            )
        }

        /**
         * The default content for displaying sticker assets.
         */
        val Stickers by lazy {
            Sections(
                titleRes = R.string.ly_img_editor_asset_library_title_stickers,
                sections = listOf(
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_emoji,
                        sourceTypes = listOf(AssetSourceType.Stickers),
                        groups = listOf("emoji"),
                        assetType = AssetType.Sticker,
                    ),
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_emoticons,
                        sourceTypes = listOf(AssetSourceType.Stickers),
                        groups = listOf("emoticons"),
                        assetType = AssetType.Sticker,
                    ),
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_craft,
                        sourceTypes = listOf(AssetSourceType.Stickers),
                        groups = listOf("craft"),
                        assetType = AssetType.Sticker,
                    ),
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_3d_stickers,
                        sourceTypes = listOf(AssetSourceType.Stickers),
                        groups = listOf("3Dstickers"),
                        assetType = AssetType.Sticker,
                    ),
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_hand,
                        sourceTypes = listOf(AssetSourceType.Stickers),
                        groups = listOf("hand"),
                        assetType = AssetType.Sticker,
                    ),
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_doodle,
                        sourceTypes = listOf(AssetSourceType.Stickers),
                        groups = listOf("doodle"),
                        assetType = AssetType.Sticker,
                    ),
                ),
            )
        }

        /**
         * The default content for displaying overlay assets.
         */
        val Overlays by lazy {
            Sections(
                titleRes = R.string.ly_img_editor_asset_library_title_overlays,
                sections = listOf(
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_videos,
                        sourceTypes = Video.sourceTypes,
                        assetType = AssetType.Video,
                        expandContent = Video,
                    ),
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_images,
                        sourceTypes = Images.sourceTypes,
                        assetType = AssetType.Image,
                        expandContent = Images,
                    ),
                    Section(
                        titleRes = R.string.ly_img_editor_asset_library_section_gallery,
                        sourceTypes = listOf(AssetSourceType.GalleryAllVisuals),
                        assetType = AssetType.Gallery,
                        expandContent = Grid(
                            titleRes = R.string.ly_img_editor_asset_library_section_gallery,
                            sourceType = AssetSourceType.GalleryAllVisuals,
                            assetType = AssetType.Gallery,
                        ),
                    ),
                ),
            )
        }

        /**
         * The default content for displaying clip assets.
         */
        val Clips by lazy {
            Overlays.copy(titleRes = R.string.ly_img_editor_asset_library_title_clips)
        }

        /**
         * The default content for displaying sticker and shape assets.
         */
        val StickersAndShapes by lazy {
            Stickers.copy(
                sections = Stickers.sections + Shapes.sections,
            )
        }
    }
}
