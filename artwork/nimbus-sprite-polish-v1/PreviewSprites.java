import javax.imageio.*;
import javax.imageio.metadata.*;
import javax.imageio.stream.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

/** Encodes magnified animation previews from the finished, native-resolution sprite sheets. */
class PreviewSprites {
    static void preview(File root, String sheetName, int height, int count, int[] delays, String output) throws Exception {
        var sheet = ImageIO.read(new File(root, sheetName));
        var writer = ImageIO.getImageWritersByFormatName("gif").next();
        try (var stream = ImageIO.createImageOutputStream(new File(root, output))) {
            writer.setOutput(stream); writer.prepareWriteSequence(null);
            for (int frame=0; frame<count; frame++) {
                var image = new BufferedImage(384, height*6, BufferedImage.TYPE_INT_RGB);
                var graphics = image.createGraphics();
                graphics.setColor(new Color(36,44,48)); graphics.fillRect(0,0,image.getWidth(),image.getHeight());
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                graphics.drawImage(sheet.getSubimage(0,frame*height,64,height),0,0,384,height*6,null);
                graphics.dispose();
                var metadata = writer.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(image),null);
                var format = metadata.getNativeMetadataFormatName();
                var tree = (IIOMetadataNode)metadata.getAsTree(format);
                var control = (IIOMetadataNode)tree.getElementsByTagName("GraphicControlExtension").item(0);
                control.setAttribute("delayTime",Integer.toString(delays[frame]));
                control.setAttribute("disposalMethod","none");
                if (frame==0) {
                    var extensions=new IIOMetadataNode("ApplicationExtensions");
                    var loop=new IIOMetadataNode("ApplicationExtension");
                    loop.setAttribute("applicationID","NETSCAPE"); loop.setAttribute("authenticationCode","2.0");
                    loop.setUserObject(new byte[]{1,0,0}); extensions.appendChild(loop); tree.appendChild(extensions);
                }
                metadata.setFromTree(format,tree);
                writer.writeToSequence(new IIOImage(image,null,metadata),null);
            }
            writer.endWriteSequence();
        } finally { writer.dispose(); }
    }
    public static void main(String[] args) throws Exception {
        var root=new File(args[0]);
        preview(root,"nimbus-wind-trail.png",16,7,new int[]{10,10,10,10,10,10,10},"trail-preview.gif");
        if(args.length==1) preview(root,"nimbus-cloudburst.png",32,8,new int[]{10,15,25,35,40,45,50,30},"cloudburst-preview.gif");
    }
}
