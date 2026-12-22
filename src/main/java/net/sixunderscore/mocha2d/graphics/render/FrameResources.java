package net.sixunderscore.mocha2d.graphics.render;

import net.sixunderscore.mocha2d.Mocha2D;
import net.sixunderscore.mocha2d.graphics.util.OrthographicCamera;
import net.sixunderscore.mocha2d.graphics.resources.ResourceManager;
import net.sixunderscore.mocha2d.util.MiscUtils;
import net.sixunderscore.mocha2d.graphics.util.*;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.vulkan.*;

public class FrameResources implements AutoCloseable {
    private final CommandPool commandPool;
    private final VkCommandBuffer commandBuffer;

    private final int maxQuads;
    private int writtenQuads;
    private int writtenTransforms;
    private int writtenTints;

    private final GpuBuffer indexBuffer;
    private final long baseIndexPtr;
    private long indexPtr;
    private int indexOffset;

    private final GpuBuffer vertexBuffer;
    private final long baseVertexPtr;
    private long vertexPtr;

    private final GpuBuffer transformBuffer;
    private final long baseTransformPtr;
    private long transformPtr;
    private int transformIndex;
    private final long transformBufferAddress;

    private final GpuBuffer tintBuffer;
    private final long baseTintPtr;
    private long tintPtr;
    private int tintIndex;
    private final long tintBufferAddress;

    public FrameResources(MemoryStack stack) {
        this.maxQuads = 0xFFFF / 4; // Unsigned short max value divided by 4 vertices in a quad
        int maxIndices = this.maxQuads * 6; // 6 indices in a quad (two triangles)
        int maxVertices = this.maxQuads * 4; // 4 vertices in a quad

        int indexBufferSizeBytes = maxIndices * Short.BYTES;
        int vertexBufferSizeBytes = maxVertices * VertexData.TOTAL_SIZE_BYTES;
        int transformBufferSizeBytes = this.maxQuads * (MiscUtils.MATRIX_2F_BYTES + Float.BYTES * 2);
        int tintBufferSizeBytes = this.maxQuads * (Float.BYTES * 4);

        this.writtenQuads = 0;
        this.writtenTransforms = 0;
        this.writtenTints = 0;

        this.commandPool = new CommandPool(stack, Mocha2D.RENDER_CONTEXT.getGraphicsQueueIndex(), VK14.VK_COMMAND_POOL_CREATE_TRANSIENT_BIT);
        this.commandBuffer = this.commandPool.allocateCommandBuffer(stack);

        this.indexBuffer = new GpuBuffer(stack, indexBufferSizeBytes, VK14.VK_BUFFER_USAGE_INDEX_BUFFER_BIT, Vma.VMA_MEMORY_USAGE_CPU_TO_GPU);
        this.baseIndexPtr = this.indexBuffer.map(stack);
        this.indexPtr = this.baseIndexPtr;
        this.indexOffset = 0;

        this.vertexBuffer = new GpuBuffer(stack, vertexBufferSizeBytes, VK14.VK_BUFFER_USAGE_VERTEX_BUFFER_BIT, Vma.VMA_MEMORY_USAGE_CPU_TO_GPU);
        this.baseVertexPtr = this.vertexBuffer.map(stack);
        this.vertexPtr = this.baseVertexPtr;

        this.transformBuffer = new GpuBuffer(stack, transformBufferSizeBytes, VK14.VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, Vma.VMA_MEMORY_USAGE_CPU_TO_GPU);
        this.baseTransformPtr = this.transformBuffer.map(stack);
        this.transformPtr = this.baseTransformPtr;
        this.transformIndex = 0;

        this.writeTransformToBuffer(1f, 0, 0, 1f, 0, 0);

        VkBufferDeviceAddressInfo bufferDeviceAddressInfo = VkBufferDeviceAddressInfo.calloc(stack)
                .sType$Default()
                .buffer(this.transformBuffer.getBuffer());
        this.transformBufferAddress = VK14.vkGetBufferDeviceAddress(Mocha2D.RENDER_CONTEXT.getLogicalDevice(), bufferDeviceAddressInfo);

        this.tintBuffer = new GpuBuffer(stack, tintBufferSizeBytes, VK14.VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT, Vma.VMA_MEMORY_USAGE_CPU_TO_GPU);
        this.baseTintPtr = this.tintBuffer.map(stack);
        this.tintPtr = this.baseTintPtr;
        this.tintIndex = 0;

        this.writeTintToBuffer((byte) 255, (byte) 255, (byte) 255, 0);

        bufferDeviceAddressInfo.buffer(this.tintBuffer.getBuffer());
        this.tintBufferAddress = VK14.vkGetBufferDeviceAddress(Mocha2D.RENDER_CONTEXT.getLogicalDevice(), bufferDeviceAddressInfo);
    }

    public int writeTransformToBuffer(float m00, float m10, float m01, float m11, float translationX, float translationY) {
        if (++this.writtenTransforms > this.maxQuads) {
            throw new RuntimeException("Cant add more than: " + this.maxQuads + " transforms per frame");
        }

        MemoryUtil.memPutFloat(this.transformPtr, m00); this.transformPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.transformPtr, m10); this.transformPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.transformPtr, m01); this.transformPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.transformPtr, m11); this.transformPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.transformPtr, translationX); this.transformPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.transformPtr, translationY); this.transformPtr += Float.BYTES;

        return this.transformIndex++;
    }

    public int writeTintToBuffer(byte r, byte g, byte b, float a) {
        if (++this.writtenTints > this.maxQuads) {
            throw new RuntimeException("Cant add more than: " + this.maxQuads + " tints per frame");
        }

        MemoryUtil.memPutFloat(this.tintPtr, MiscUtils.srgbToLinearColor(r)); this.tintPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.tintPtr, MiscUtils.srgbToLinearColor(g)); this.tintPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.tintPtr, MiscUtils.srgbToLinearColor(b)); this.tintPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.tintPtr, a); this.tintPtr += Float.BYTES;

        return this.tintIndex++;
    }

    public void writeQuadToBuffers(
            int imageIndex,
            float topLeftU, float topLeftV, float topRightU, float topRightV, float bottomLeftU, float bottomLeftV, float bottomRightU, float bottomRightV,
            float bottomLeftX, float bottomLeftY, float bottomRightX, float bottomRightY, float topLeftX, float topLeftY, float topRightX, float topRightY,
            int transformIndex, int tintIndex
    ) {
        if (++this.writtenQuads > this.maxQuads) {
            throw new RuntimeException("Cant add more than: " + this.maxQuads + " quads per frame");
        }

        // ---- Writing index data for quad ----
        short currentBase = (short) this.indexOffset;

        MemoryUtil.memPutShort(this.indexPtr, currentBase); this.indexPtr += Short.BYTES;
        MemoryUtil.memPutShort(this.indexPtr, (short) (currentBase + 1)); this.indexPtr += Short.BYTES;
        MemoryUtil.memPutShort(this.indexPtr, (short) (currentBase + 2)); this.indexPtr += Short.BYTES;
        MemoryUtil.memPutShort(this.indexPtr, (short) (currentBase + 1)); this.indexPtr += Short.BYTES;
        MemoryUtil.memPutShort(this.indexPtr, (short) (currentBase + 3)); this.indexPtr += Short.BYTES;
        MemoryUtil.memPutShort(this.indexPtr, (short) (currentBase + 2)); this.indexPtr += Short.BYTES;

        this.indexOffset += 4;

        // ---- Writing vertex data for quad ----
        int transformIdx = Math.clamp(transformIndex, 0, this.transformIndex - 1);
        int tintIdx = Math.clamp(tintIndex, 0, this.tintIndex - 1);

        MemoryUtil.memPutFloat(this.vertexPtr, bottomLeftX); this.vertexPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.vertexPtr, bottomLeftY); this.vertexPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.vertexPtr, topLeftU); this.vertexPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.vertexPtr, topLeftV); this.vertexPtr += Float.BYTES;
        MemoryUtil.memPutInt(this.vertexPtr, imageIndex); this.vertexPtr += Integer.BYTES;
        MemoryUtil.memPutInt(this.vertexPtr, transformIdx); this.vertexPtr += Integer.BYTES;
        MemoryUtil.memPutInt(this.vertexPtr, tintIdx); this.vertexPtr += Integer.BYTES;

        MemoryUtil.memPutFloat(this.vertexPtr, bottomRightX); this.vertexPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.vertexPtr, bottomRightY); this.vertexPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.vertexPtr, topRightU); this.vertexPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.vertexPtr, topRightV); this.vertexPtr += Float.BYTES;
        MemoryUtil.memPutInt(this.vertexPtr, imageIndex); this.vertexPtr += Integer.BYTES;
        MemoryUtil.memPutInt(this.vertexPtr, transformIdx); this.vertexPtr += Integer.BYTES;
        MemoryUtil.memPutInt(this.vertexPtr, tintIdx); this.vertexPtr += Integer.BYTES;

        MemoryUtil.memPutFloat(this.vertexPtr, topLeftX); this.vertexPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.vertexPtr, topLeftY); this.vertexPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.vertexPtr, bottomLeftU); this.vertexPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.vertexPtr, bottomLeftV); this.vertexPtr += Float.BYTES;
        MemoryUtil.memPutInt(this.vertexPtr, imageIndex); this.vertexPtr += Integer.BYTES;
        MemoryUtil.memPutInt(this.vertexPtr, transformIdx); this.vertexPtr += Integer.BYTES;
        MemoryUtil.memPutInt(this.vertexPtr, tintIdx); this.vertexPtr += Integer.BYTES;

        MemoryUtil.memPutFloat(this.vertexPtr, topRightX); this.vertexPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.vertexPtr, topRightY); this.vertexPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.vertexPtr, bottomRightU); this.vertexPtr += Float.BYTES;
        MemoryUtil.memPutFloat(this.vertexPtr, bottomRightV); this.vertexPtr += Float.BYTES;
        MemoryUtil.memPutInt(this.vertexPtr, imageIndex); this.vertexPtr += Integer.BYTES;
        MemoryUtil.memPutInt(this.vertexPtr, transformIdx); this.vertexPtr += Integer.BYTES;
        MemoryUtil.memPutInt(this.vertexPtr, tintIdx); this.vertexPtr += Integer.BYTES;
    }

    public void recordCommands(MemoryStack stack, SwapChain swapChain, ResourceManager resourceManager, ViewportScissor viewportScissor, GraphicsPipeline pipeline, int imageIndex, VkClearColorValue clearColorValue, OrthographicCamera camera) {
        VK14.vkResetCommandPool(Mocha2D.RENDER_CONTEXT.getLogicalDevice(), this.commandPool.getPool(), 0);
        VkCommandBufferBeginInfo commandBufferBeginInfo = VkCommandBufferBeginInfo.calloc(stack)
                .sType$Default()
                .flags(VK14.VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT);
        VK14.vkBeginCommandBuffer(this.commandBuffer, commandBufferBeginInfo);

        // Acquire barrier
        VkImageMemoryBarrier2.Buffer imageBarrier = VkImageMemoryBarrier2.calloc(1, stack);
        imageBarrier.get(0)
                .sType$Default()
                .srcStageMask(VK14.VK_PIPELINE_STAGE_2_TOP_OF_PIPE_BIT)
                .dstStageMask(VK14.VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT)
                .srcAccessMask(VK14.VK_ACCESS_2_NONE)
                .dstAccessMask(VK14.VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT)
                .oldLayout(VK14.VK_IMAGE_LAYOUT_UNDEFINED)
                .newLayout(VK14.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
                .srcQueueFamilyIndex(VK14.VK_QUEUE_FAMILY_IGNORED)
                .dstQueueFamilyIndex(VK14.VK_QUEUE_FAMILY_IGNORED)
                .image(swapChain.getImage(imageIndex))
                .subresourceRange(s -> s.set(VK14.VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1));
        VkDependencyInfo barrierDependencyInfo = VkDependencyInfo.calloc(stack)
                .sType$Default()
                .pImageMemoryBarriers(imageBarrier);
        VK14.vkCmdPipelineBarrier2(this.commandBuffer, barrierDependencyInfo);

        VK14.nvkCmdPushConstants(this.commandBuffer, pipeline.getLayout(), VK14.VK_SHADER_STAGE_VERTEX_BIT, 0, MiscUtils.MATRIX_4F_BYTES, camera.getMatrixPointer());
        VK14.vkCmdPushConstants(this.commandBuffer, pipeline.getLayout(), VK14.VK_SHADER_STAGE_VERTEX_BIT, MiscUtils.MATRIX_4F_BYTES, stack.longs(this.transformBufferAddress));
        VK14.vkCmdPushConstants(this.commandBuffer, pipeline.getLayout(), VK14.VK_SHADER_STAGE_FRAGMENT_BIT, MiscUtils.MATRIX_4F_BYTES + 8, stack.longs(this.tintBufferAddress));

        VkClearValue clearValue = VkClearValue.calloc(stack).color(clearColorValue);
        VkRenderingAttachmentInfo.Buffer colorAttachments = VkRenderingAttachmentInfo.calloc(1, stack);
        colorAttachments.get(0)
                .sType$Default()
                .imageView(swapChain.getImageView(imageIndex))
                .imageLayout(VK14.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
                .loadOp(VK14.VK_ATTACHMENT_LOAD_OP_CLEAR)
                .storeOp(VK14.VK_ATTACHMENT_STORE_OP_STORE)
                .clearValue(clearValue);
        VkRenderingInfo renderingInfo = VkRenderingInfo.calloc(stack)
                .sType$Default()
                .renderArea(viewportScissor.getScissor().get(0))
                .layerCount(1)
                .pColorAttachments(colorAttachments);
        VK14.vkCmdBeginRendering(this.commandBuffer, renderingInfo);

        VK14.vkCmdBindPipeline(this.commandBuffer, VK14.VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline.getPipeline());
        VK14.vkCmdBindDescriptorSets(this.commandBuffer, VK14.VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline.getLayout(), 0, stack.longs(resourceManager.getDescriptorSet()), null);
        VK14.vkCmdSetViewport(this.commandBuffer, 0, viewportScissor.getViewport());
        VK14.vkCmdSetScissor(this.commandBuffer, 0, viewportScissor.getScissor());
        VK14.vkCmdBindVertexBuffers(this.commandBuffer, 0, stack.longs(this.vertexBuffer.getBuffer()), stack.longs(0));
        VK14.vkCmdBindIndexBuffer(this.commandBuffer, this.indexBuffer.getBuffer(), 0, VK14.VK_INDEX_TYPE_UINT16);

        VK14.vkCmdDrawIndexed(this.commandBuffer, this.writtenQuads * 6, 1, 0, 0, 0);

        VK14.vkCmdEndRendering(this.commandBuffer);

        // Present barrier
        imageBarrier.get(0)
                .srcStageMask(VK14.VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT)
                .dstStageMask(VK14.VK_PIPELINE_STAGE_2_BOTTOM_OF_PIPE_BIT)
                .srcAccessMask(VK14.VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT)
                .dstAccessMask(VK14.VK_ACCESS_2_NONE)
                .oldLayout(VK14.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
                .newLayout(KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR);
        VK14.vkCmdPipelineBarrier2(this.commandBuffer, barrierDependencyInfo);

        VK14.vkEndCommandBuffer(this.commandBuffer);
    }

    public void submitCommandBuffer(MemoryStack stack, long waitSemaphore, long signalSemaphore, long signalFence) {
        VkSemaphoreSubmitInfo.Buffer waitSemaphoreSubmitInfo = VkSemaphoreSubmitInfo.calloc(1, stack);
        waitSemaphoreSubmitInfo.get(0)
                .sType$Default()
                .semaphore(waitSemaphore)
                .stageMask(VK14.VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT);

        VkSemaphoreSubmitInfo.Buffer signalSemaphoreSubmitInfo = VkSemaphoreSubmitInfo.calloc(1, stack);
        signalSemaphoreSubmitInfo.get(0)
                .sType$Default()
                .semaphore(signalSemaphore)
                .stageMask(VK14.VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT);

        VkCommandBufferSubmitInfo.Buffer commandBufferSubmitInfo = VkCommandBufferSubmitInfo.calloc(1, stack);
        commandBufferSubmitInfo.get(0)
                .sType$Default()
                .commandBuffer(this.commandBuffer);

        VkSubmitInfo2.Buffer submitInfo = VkSubmitInfo2.calloc(1, stack);
        submitInfo.get(0)
                .sType$Default()
                .pWaitSemaphoreInfos(waitSemaphoreSubmitInfo)
                .pSignalSemaphoreInfos(signalSemaphoreSubmitInfo)
                .pCommandBufferInfos(commandBufferSubmitInfo);

        VK14.vkQueueSubmit2(Mocha2D.RENDER_CONTEXT.getGraphicsQueue(), submitInfo, signalFence);
    }

    public void reset() {
        this.writtenQuads = 0;
        this.writtenTransforms = 0;
        this.writtenTints = 0;

        this.vertexPtr = this.baseVertexPtr;

        this.indexPtr = this.baseIndexPtr;
        this.indexOffset = 0;

        this.transformPtr = this.baseTransformPtr + (MiscUtils.MATRIX_2F_BYTES + Float.BYTES * 2);
        this.transformIndex = 1;

        this.tintPtr = this.baseTintPtr + (Float.BYTES * 4);
        this.tintIndex = 1;
    }

    @Override
    public void close() {
        this.commandPool.close();
        this.indexBuffer.close();
        this.vertexBuffer.close();
        this.transformBuffer.close();
        this.tintBuffer.close();
    }
}
